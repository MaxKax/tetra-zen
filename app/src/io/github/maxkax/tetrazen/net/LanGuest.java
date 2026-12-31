package io.github.maxkax.tetrazen.net;

import io.github.maxkax.tetrazen.core.Replay;

import java.io.BufferedReader;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class LanGuest {
    private LanGuest() {}

    /** Runs until close(). */
    public static final class Search {
        private final List<Lan.Target> found = new ArrayList<>();
        private final DatagramSocket socket;

        public Search() throws IOException {
            socket = new DatagramSocket();
            socket.setBroadcast(true);
            socket.setSoTimeout(1000);
            Connection.thread(this::runLoop, "search");
        }

        private void runLoop() {
            byte[] f = (Lan.QUERY + " " + Lan.PROTOCOL).getBytes(StandardCharsets.UTF_8),
                    b = new byte[200];
            long next = System.nanoTime();
            while (!socket.isClosed()) {
                if (System.nanoTime() - next >= 0) {
                    next = System.nanoTime() + 1_000_000_000L;
                    for (InetAddress a : Lan.broadcastAddresses())
                        try {
                            socket.send(new DatagramPacket(f, f.length, a, Lan.SEARCH_PORT));
                        } catch (IOException e) { // this network doesn't work
                        }
                }
                try {
                    DatagramPacket p = new DatagramPacket(b, b.length);
                    socket.receive(p);
                    String[] t =
                            new String(b, 0, p.getLength(), StandardCharsets.UTF_8).split(" ", 4);
                    if (t.length == 4 && t[0].equals(Lan.REPLY))
                        add(
                                new Lan.Target(
                                        Replay.name(t[3]),
                                        p.getAddress().getHostAddress(),
                                        Integer.parseInt(t[2])));
                } catch (SocketTimeoutException e) { // keep asking
                } catch (IOException | NumberFormatException e) { // closed or nonsense
                }
            }
        }

        private synchronized void add(Lan.Target z) {
            found.removeIf(a -> a.toString().equals(z.toString()));
            if (found.size() < 20) found.add(z);
        }

        /** Games heard from in the last seconds, each listed once. */
        public synchronized List<Lan.Target> list() {
            found.removeIf(a -> System.nanoTime() - a.seen > 3_500_000_000L);
            List<Lan.Target> l = new ArrayList<>(found);
            // A game on the same device also answers via our own LAN address.
            List<String> ownAddresses = Lan.addresses();
            for (Iterator<Lan.Target> i = l.iterator(); i.hasNext(); ) {
                Lan.Target z = i.next();
                if (z.address.equals("127.0.0.1"))
                    for (Lan.Target a : found)
                        if (a.port == z.port && ownAddresses.contains(a.address)) {
                            i.remove();
                            break;
                        }
            }
            l.sort((a, b) -> (a.name + a).compareTo(b.name + b));
            return l;
        }

        public void close() {
            socket.close();
        }
    }

    /** Called from a separate thread. */
    public interface Listener {
        void connected(Connection v);

        /** One of the reasons in Lan. */
        void declined(String reason);
    }

    public static final class Joining {
        private volatile Socket socket;
        private volatile boolean cancelled;

        public void cancel() {
            cancelled = true;
            Socket s = socket;
            if (s != null)
                try {
                    s.close();
                } catch (IOException e) { // already closed
                }
        }
    }

    public static Joining join(Lan.Target z, String name, Listener h) {
        Joining b = new Joining();
        Connection.thread(
                () -> {
                    String reason = Lan.NO_ANSWER;
                    try {
                        Socket s = new Socket();
                        b.socket = s;
                        BufferedReader r = greeting(s, z, name, "-", 0);
                        // Heartbeats show that we are still there until the host answers.
                        Thread heartbeat =
                                new Thread(
                                        () -> {
                                            try {
                                                while (true) {
                                                    LanHost.write(s, "");
                                                    Thread.sleep(200);
                                                }
                                            } catch (IOException | InterruptedException e) { // done
                                            }
                                        });
                        heartbeat.setDaemon(true);
                        heartbeat.start();
                        s.setSoTimeout(65000);
                        String a = Connection.line(r, 200);
                        heartbeat.interrupt();
                        heartbeat.join();
                        if (a == null) throw new IOException("closed");
                        String[] t = a.split(" ", 4);
                        if (t[0].equals("NO") && t.length > 1) reason = t[1];
                        if (t[0].equals("OK") && t.length == 4 && !b.cancelled) {
                            Connection v = new Connection(Replay.name(t[3]), t[1]);
                            v.reconnect(() -> connectAgain(v, z, name));
                            LanHost.write(s, "*");
                            v.replaceSocket(s, r, 0);
                            h.connected(v);
                            return;
                        }
                        s.close();
                    } catch (IOException
                            | InterruptedException
                            | RuntimeException e) { // the reason is set already
                    }
                    if (!b.cancelled) h.declined(reason);
                },
                "join");
        return b;
    }

    private static BufferedReader greeting(
            Socket s, Lan.Target z, String name, String session, int has) throws IOException {
        s.connect(new InetSocketAddress(z.address, z.port), 4000);
        s.setTcpNoDelay(true);
        s.setSoTimeout(4000);
        LanHost.write(
                s,
                Lan.HELLO
                        + " "
                        + Lan.PROTOCOL
                        + " "
                        + Replay.RULES
                        + " "
                        + session
                        + " "
                        + has
                        + " "
                        + Replay.name(name));
        return Connection.reader(s);
    }

    private static void connectAgain(Connection v, Lan.Target z, String name) {
        while (!v.isClosed() && !v.connected()) {
            Socket s = new Socket();
            try {
                BufferedReader r = greeting(s, z, name, v.session, v.receivedUpTo());
                String a = Connection.line(r, 200);
                String[] t = a == null ? new String[0] : a.split(" ", 4);
                if (t.length == 4 && t[0].equals("OK")) {
                    v.replaceSocket(s, r, Integer.parseInt(t[2]));
                    return;
                }
                s.close();
                Thread.sleep(1000);
            } catch (IOException | RuntimeException e) {
                try {
                    s.close();
                    Thread.sleep(1000);
                } catch (IOException | InterruptedException x) { // try again
                }
            } catch (InterruptedException e) {
                return;
            }
        }
    }
}
