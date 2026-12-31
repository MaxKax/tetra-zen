package io.github.maxkax.tetrazen.net;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Lines over TCP. Important ones are numbered, so nothing is missing on a new socket after a
 * dropout. Reading and writing run on their own threads.
 */
public final class Connection {
    static final int SILENCE_MS = 5000, HEARTBEAT_MS = 1000, MAX_LINE = 20000, MAX_QUEUED = 20000;
    public final String name, session;
    private final List<String> sent = new ArrayList<>();
    private int received;
    private final ConcurrentLinkedQueue<String> incoming = new ConcurrentLinkedQueue<>();
    private LinkedBlockingQueue<String> out;
    private Socket socket;
    private boolean closed;

    /** Reconnects as a guest, null for the host. */
    private Runnable reconnect;

    Connection(String name, String session) {
        this.name = name;
        this.session = session;
    }

    void reconnect(Runnable r) {
        reconnect = r;
    }

    public synchronized boolean connected() {
        return socket != null;
    }

    public synchronized boolean isClosed() {
        return closed;
    }

    synchronized int receivedUpTo() {
        return received;
    }

    /** Next line or null. */
    public String next() {
        return incoming.poll();
    }

    /** Arrives even if the connection drops in between. */
    public synchronized void send(String text) {
        sent.add(text);
        if (out != null) out.add(sent.size() + " " + text);
    }

    /** May get lost when the connection drops. */
    public synchronized void sendTransient(String text) {
        if (out != null) out.add("* " + text);
    }

    /** Takes a new socket and resends what the other side doesn't have yet. */
    synchronized void replaceSocket(Socket s, BufferedReader r, int hasUpTo) throws IOException {
        if (closed) {
            s.close();
            return;
        }
        disconnect(socket);
        s.setTcpNoDelay(true);
        s.setSoTimeout(SILENCE_MS);
        socket = s;
        LinkedBlockingQueue<String> q = out = new LinkedBlockingQueue<>();
        for (int i = Math.max(0, hasUpTo); i < sent.size(); i++) q.add(i + 1 + " " + sent.get(i));
        thread(() -> read(s, r), "read");
        thread(() -> write(s, q), "write");
    }

    static void thread(Runnable r, String name) {
        Thread t = new Thread(r, "lan-" + name);
        t.setDaemon(true);
        t.start();
    }

    private void read(Socket s, BufferedReader r) {
        try {
            for (String z; (z = line(r, MAX_LINE)) != null; ) {
                int p = z.indexOf(' ');
                if (z.equals("*")) continue;
                if (p < 1 || incoming.size() > MAX_QUEUED) throw new IOException("line");
                String text = z.substring(p + 1);
                if (z.startsWith("* ")) {
                    incoming.add(text);
                    continue;
                }
                int number = Integer.parseInt(z.substring(0, p));
                synchronized (this) {
                    if (socket != s) return;
                    if (number > received + 1) throw new IOException("gap");
                    if (number <= received) continue;
                    received = number;
                    incoming.add(text);
                }
            }
        } catch (IOException | NumberFormatException e) { // disconnected below
        }
        disconnect(s);
    }

    private void write(Socket s, LinkedBlockingQueue<String> q) {
        try {
            OutputStream o = s.getOutputStream();
            while (!s.isClosed()) {
                String z = q.poll(HEARTBEAT_MS, TimeUnit.MILLISECONDS);
                StringBuilder b = new StringBuilder(z == null ? "*" : z).append('\n');
                while ((z = q.poll()) != null) b.append(z).append('\n');
                o.write(b.toString().getBytes(StandardCharsets.UTF_8));
                o.flush();
            }
        } catch (IOException | InterruptedException e) {
            disconnect(s);
        }
    }

    /** Like readLine but with a limit. */
    static String line(BufferedReader r, int max) throws IOException {
        StringBuilder b = new StringBuilder();
        for (int c; (c = r.read()) >= 0; ) {
            if (c == '\n') return b.toString();
            if (b.length() >= max) throw new IOException("line too long");
            b.append((char) c);
        }
        return null;
    }

    static BufferedReader reader(Socket s) throws IOException {
        return new BufferedReader(
                new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
    }

    private void disconnect(Socket s) {
        if (s == null) return;
        try {
            s.close();
        } catch (IOException e) { // already closed
        }
        Runnable r = null;
        synchronized (this) {
            if (socket != s) return;
            socket = null;
            out = null;
            if (!closed) r = reconnect;
        }
        if (r != null) thread(r, "reconnect");
    }

    /** Cuts the socket like a dead spot would. Only for tests. */
    public void cut() {
        Socket s;
        synchronized (this) {
            s = socket;
        }
        disconnect(s);
    }

    /** Sends what is left and closes. */
    public void close() {
        LinkedBlockingQueue<String> q;
        Socket s;
        synchronized (this) {
            if (closed) return;
            closed = true;
            q = out;
            s = socket;
        }
        if (s == null) return;
        thread(
                () -> {
                    try {
                        for (int i = 0; i < 20 && !q.isEmpty(); i++) Thread.sleep(25);
                        Thread.sleep(100);
                    } catch (InterruptedException e) { // close right away
                    }
                    disconnect(s);
                },
                "close");
    }
}
