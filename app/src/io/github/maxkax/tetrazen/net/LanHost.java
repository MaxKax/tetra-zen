package io.github.maxkax.tetrazen.net;

import io.github.maxkax.tetrazen.core.Replay;

import java.io.BufferedReader;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Open LAN game: answers searches and accepts exactly one player. */
public final class LanHost {
    /** Called from a separate thread. */
    public interface Listener {
        /** Someone wants to join. Call reply exactly once. */
        void joinRequest(String name, String address, Reply reply);

        void withdrawn();

        void connected(Connection v);
    }

    public interface Reply {
        void answer(boolean accepted);
    }

    private final String name;
    private final Listener listener;
    private final ServerSocket server;
    private DatagramSocket search;
    private Connection connection;
    private boolean closed, asked;
    private final Semaphore slots = new Semaphore(6);

    public LanHost(String name, Listener listener) throws IOException {
        this(name, Lan.PORT, listener);
    }

    public LanHost(String name, int port, Listener listener) throws IOException {
        this.name = Replay.name(name);
        this.listener = listener;
        ServerSocket s = new ServerSocket();
        try {
            s.setReuseAddress(true);
            s.bind(new InetSocketAddress(port));
        } catch (IOException e) {
            // Port taken, maybe by a second copy: let the system pick a free one.
            s.close();
            s = new ServerSocket(0);
        }
        server = s;
        Connection.thread(this::acceptGuest, "accept");
        try {
            search = new DatagramSocket(null);
            search.setReuseAddress(true);
            search.bind(new InetSocketAddress(Lan.SEARCH_PORT));
            Connection.thread(this::answer, "answer");
        } catch (IOException e) {
            search = null;
        }
    }

    public int port() {
        return server.getLocalPort();
    }

    private void answer() {
        byte[] b = new byte[200];
        while (!search.isClosed()) {
            try {
                DatagramPacket p = new DatagramPacket(b, b.length);
                search.receive(p);
                if (!new String(b, 0, p.getLength(), StandardCharsets.UTF_8)
                        .equals(Lan.QUERY + " " + Lan.PROTOCOL)) continue;
                synchronized (this) {
                    if (connection != null) continue;
                }
                byte[] a =
                        (Lan.REPLY + " " + Lan.PROTOCOL + " " + port() + " " + name)
                                .getBytes(StandardCharsets.UTF_8);
                search.send(new DatagramPacket(a, a.length, p.getSocketAddress()));
            } catch (IOException e) { // closed or reply not deliverable
            }
        }
    }

    private void acceptGuest() {
        while (!server.isClosed()) {
            try {
                Socket s = server.accept();
                if (!slots.tryAcquire()) {
                    s.close();
                    continue;
                }
                Connection.thread(
                        () -> {
                            try {
                                greet(s);
                            } finally {
                                slots.release();
                            }
                        },
                        "greet");
            } catch (IOException e) { // closed
            }
        }
    }

    private void greet(Socket s) {
        try {
            s.setSoTimeout(3000);
            BufferedReader r = Connection.reader(s);
            String z = Connection.line(r, 200);
            String[] t = z == null ? new String[0] : z.split(" ", 6);
            if (t.length != 6 || !t[0].equals(Lan.HELLO)) {
                s.close();
                return;
            }
            if (!t[1].equals("" + Lan.PROTOCOL) || !t[2].equals("" + Replay.RULES)) {
                sendDecline(s, Lan.VERSION);
                return;
            }
            int has = Integer.parseInt(t[4]);
            Connection v;
            boolean free;
            synchronized (this) {
                v = connection;
                free = !closed && v == null && !asked;
                if (free) asked = true;
            }
            if (v != null && v.session.equals(t[3])) {
                write(s, "OK " + v.session + " " + v.receivedUpTo() + " " + name);
                v.replaceSocket(s, r, has);
                return;
            }
            if (!free) {
                sendDecline(s, Lan.BUSY);
                return;
            }
            ask(s, r, Replay.name(t[5]));
        } catch (IOException | RuntimeException e) {
            try {
                s.close();
            } catch (IOException x) { // already closed
            }
        }
    }

    private void ask(Socket s, BufferedReader r, String guest) throws IOException {
        CountDownLatch answered = new CountDownLatch(1);
        boolean[] accepted = new boolean[1];
        try {
            listener.joinRequest(
                    guest,
                    s.getInetAddress().getHostAddress(),
                    j -> {
                        accepted[0] = j;
                        answered.countDown();
                    });
            // The guest sends heartbeats meanwhile, otherwise the request counts as withdrawn.
            long until = System.nanoTime() + 60_000_000_000L;
            while (!answered.await(10, TimeUnit.MILLISECONDS)) {
                if (System.nanoTime() > until || Connection.line(r, 10) == null)
                    throw new IOException("guest left");
            }
            if (!accepted[0]) {
                sendDecline(s, Lan.DECLINED);
                return;
            }
            Connection v = new Connection(guest, Long.toHexString(new SecureRandom().nextLong()));
            synchronized (this) {
                if (closed) throw new IOException("closed");
                connection = v;
            }
            write(s, "OK " + v.session + " 0 " + name);
            v.replaceSocket(s, r, 0);
            listener.connected(v);
        } catch (IOException e) {
            if (answered.getCount() > 0) listener.withdrawn();
            throw e;
        } catch (InterruptedException e) {
            throw new IOException(e);
        } finally {
            synchronized (this) {
                asked = false;
            }
        }
    }

    private static void sendDecline(Socket s, String reason) throws IOException {
        write(s, "NO " + reason);
        s.close();
    }

    static void write(Socket s, String z) throws IOException {
        s.getOutputStream().write((z + "\n").getBytes(StandardCharsets.UTF_8));
        s.getOutputStream().flush();
    }

    /** Accepts nobody else. An existing connection stays but can't be renewed. */
    public void close() {
        synchronized (this) {
            closed = true;
        }
        try {
            server.close();
        } catch (IOException e) { // already closed
        }
        if (search != null) search.close();
    }
}
