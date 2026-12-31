import io.github.maxkax.tetrazen.core.*;
import io.github.maxkax.tetrazen.net.*;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** LAN with both sides in one program and a delayed pipe in between. */
public class LanTests extends TestBase {
    static class Pipe {
        final ServerSocket s = new ServerSocket(0);
        final int target, ms;
        final List<Socket> sockets = new CopyOnWriteArrayList<>();
        volatile boolean dead;

        Pipe(int target, int ms) throws IOException {
            this.target = target;
            this.ms = ms;
            thread(
                    () -> {
                        while (true) {
                            Socket a = s.accept();
                            if (dead) {
                                a.close();
                                continue;
                            }
                            Socket b = new Socket("127.0.0.1", this.target);
                            sockets.add(a);
                            sockets.add(b);
                            pump(a, b);
                            pump(b, a);
                        }
                    });
        }

        void pump(Socket a, Socket b) {
            LinkedBlockingQueue<Object[]> q = new LinkedBlockingQueue<>();
            Random r = new Random(1);
            thread(
                    () -> {
                        byte[] p = new byte[4096];
                        try {
                            int n;
                            while ((n = a.getInputStream().read(p)) > 0)
                                q.add(
                                        new Object[] {
                                            System.nanoTime()
                                                    + (ms / 2 + r.nextInt(ms + 1)) * 1000000L,
                                            Arrays.copyOf(p, n)
                                        });
                        } finally {
                            q.add(new Object[] {0L, null});
                        }
                    });
            thread(
                    () -> {
                        try {
                            while (true) {
                                Object[] o = q.take();
                                if (o[1] == null) break;
                                long w = (Long) o[0] - System.nanoTime();
                                if (w > 0) Thread.sleep(w / 1000000, (int) (w % 1000000));
                                b.getOutputStream().write((byte[]) o[1]);
                            }
                        } finally {
                            a.close();
                            b.close();
                        }
                    });
        }

        void cut() throws IOException {
            for (Socket x : sockets) x.close();
            sockets.clear();
        }
    }

    interface Body {
        void run() throws Exception;
    }

    static void thread(Body l) {
        Thread t =
                new Thread(
                        () -> {
                            try {
                                l.run();
                            } catch (Exception e) {
                            }
                        });
        t.setDaemon(true);
        t.start();
    }

    /** Connected pair: v[0] host, v[1] guest. */
    static class Pair {
        LanHost g;
        Pipe pipe;
        Connection[] v = new Connection[2];

        Pair(int ms) throws Exception {
            SynchronousQueue<Connection> a = new SynchronousQueue<>(), b = new SynchronousQueue<>();
            g =
                    new LanHost(
                            "Host",
                            0,
                            new LanHost.Listener() {
                                public void joinRequest(String n, String ad, LanHost.Reply w) {
                                    is("Guest", n, "name");
                                    w.answer(true);
                                }

                                public void withdrawn() {}

                                public void connected(Connection v) {
                                    try {
                                        a.put(v);
                                    } catch (InterruptedException e) {
                                    }
                                }
                            });
            pipe = new Pipe(g.port(), ms);
            LanGuest.join(
                    Lan.target("127.0.0.1:" + pipe.s.getLocalPort()),
                    "Guest",
                    new LanGuest.Listener() {
                        public void connected(Connection v) {
                            try {
                                b.put(v);
                            } catch (InterruptedException e) {
                            }
                        }

                        public void declined(String gr) {
                            System.out.println("declined " + gr);
                        }
                    });
            v[0] = a.poll(10, TimeUnit.SECONDS);
            v[1] = b.poll(10, TimeUnit.SECONDS);
            if (v[0] == null || v[1] == null) throw new IllegalStateException("no connection");
        }
    }

    static LanDuel[] match(Pair p, int until) {
        Options a = Bot.options(), b = Bot.options();
        b.das = 90;
        b.softDrop = 0;
        return new LanDuel[] {
            new LanDuel(p.v[0], true, until, a, "Host"), new LanDuel(p.v[1], false, 1, b, "Guest")
        };
    }

    /** Bots play both sides, 4 ms of game time per millisecond. */
    static void play(LanDuel[] d, int s0, int s1, BooleanSupplier until, int atMost)
            throws Exception {
        Bot[] k = {new Bot(s0, 3, Runnable::run), new Bot(s1, 4, Runnable::run)};
        Game[] old = new Game[2];
        long end = System.nanoTime() + atMost * 1000000000L;
        while (!until.getAsBoolean() && System.nanoTime() < end) {
            for (int i = 0; i < 2; i++) {
                if (d[i].game(0) != old[i]) {
                    old[i] = d[i].game(0);
                    k[i] = new Bot(i == 0 ? s0 : s1, i + 5, Runnable::run);
                }
                for (int q = 0; q < 4; q++) {
                    if (d[i].isOpen()) k[i].step(d[i].game(0));
                    d[i].advance(1);
                }
            }
            Thread.sleep(1);
        }
    }

    static boolean bothOver(LanDuel[] d) {
        return d[0].state() == Duel.MATCH_OVER && d[1].state() == Duel.MATCH_OVER;
    }

    static void lan() throws Exception {
        List<Future<?>> l = new ArrayList<>();
        ExecutorService x =
                Executors.newCachedThreadPool(
                        r -> {
                            Thread t = new Thread(r);
                            t.setDaemon(true);
                            return t;
                        });
        l.add(
                x.submit(
                        () -> {
                            fullMatch();
                            return 0;
                        }));
        l.add(
                x.submit(
                        () -> {
                            dropouts();
                            return 0;
                        }));
        l.add(
                x.submit(
                        () -> {
                            badInput();
                            return 0;
                        }));
        l.add(
                x.submit(
                        () -> {
                            search();
                            return 0;
                        }));
        for (Future<?> f : l) f.get(80, TimeUnit.SECONDS);
    }

    static void fullMatch() throws Exception {
        Pair p = new Pair(20);
        LanDuel[] d = match(p, 2);
        play(d, 10, 6, () -> bothOver(d), 40);
        for (LanDuel n : d) if (n.error != null) n.error.printStackTrace();
        is("2 0", d[0].wins[0] + " " + d[0].wins[1], "host wins");
        is("0 2", d[1].wins[0] + " " + d[1].wins[1], "guest sees the same");
        is(2, d[1].winsNeeded, "match length adopted");
        is("0 1", d[0].matchWinner() + " " + d[1].matchWinner(), "winner");
        for (int i = 0; i < 2; i++) {
            Replay a = Replay.read(d[i].replay().toText());
            a.check();
            is(2, a.rounds.size(), "rounds in the replay");
        }
        // The round looks the same on both sides
        for (int r = 0; r < 2; r++)
            for (int f = 0; f < 2; f++) {
                ReplayPlayer a = new ReplayPlayer(d[0].replay().rounds.get(r)),
                        b = new ReplayPlayer(d[1].replay().rounds.get(r));
                a.go(a.duration);
                b.go(b.duration);
                int t = Math.min(a.game(f).time(), b.game(1 - f).time());
                a.go(t);
                b.go(t);
                is(a.game(f).checksum(), b.game(1 - f).checksum(), "round " + r + " board " + f);
                isTrue(t > 3000, "long enough");
            }
        // A rematch needs both
        d[0].requestRematch();
        play(d, 1, 1, () -> d[1].opponentAsksRematch(), 5);
        isTrue(d[1].opponentAsksRematch() && d[0].state() == Duel.MATCH_OVER, "rematch asked");
        d[1].requestRematch();
        play(d, 1, 1, () -> d[0].isOpen() && d[1].isOpen() && d[0].game(0).time() > 500, 10);
        is("0 0", d[0].wins[0] + " " + d[1].wins[1], "from the start");
        isTrue(d[0].isOpen(), "rematch running");
        d[1].leave();
        play(new LanDuel[] {d[0], d[1]}, 1, 1, () -> d[0].state() == Duel.MATCH_OVER, 5);
        is("0 1", d[0].matchWinner() + " " + d[0].reason(), "guest gives up");
        play(d, 1, 1, () -> d[0].hasOpponentLeft(), 5);
        isTrue(d[0].hasOpponentLeft(), "gone");
        p.g.close();
    }

    static void dropouts() throws Exception {
        Pair p = new Pair(10);
        LanDuel[] d = match(p, 1);
        play(d, 5, 5, () -> d[0].game(0).time() > 4000 && d[1].game(0).time() > 4000, 15);
        for (int i = 0; i < 3; i++) {
            p.pipe.cut();
            int z = d[0].game(0).time();
            play(
                    d,
                    5,
                    5,
                    () ->
                            !d[0].isWaiting()
                                    && !d[1].isWaiting()
                                    && d[0].game(0).time() > z + 2000
                                    && d[1].game(0).time() > z + 2000,
                    15);
            isTrue(d[0].isOpen() && d[1].isOpen(), "after dropout " + i + " it goes on");
        }
        // In the background: both stop, then it goes on
        d[1].setAway(true);
        play(d, 5, 5, () -> d[0].isWaiting(), 5);
        isTrue(d[0].isWaiting(), "host waits");
        int z = d[0].game(0).time();
        for (int i = 0; i < 100; i++) d[0].advance(10);
        is(z, d[0].game(0).time(), "board stands still");
        d[1].setAway(false);
        play(d, 5, 5, () -> d[0].game(0).time() > z + 1000 && d[1].game(0).time() > z + 1000, 10);
        isTrue(d[0].game(0).time() > z, "running again");
        // Away for too long: lost
        d[1].setAway(true);
        play(d, 5, 5, () -> d[0].isWaiting(), 5);
        d[0].advance(LanDuel.PATIENCE_MS);
        is("0 2", d[0].matchWinner() + " " + d[0].reason(), "guest missing");
        play(new LanDuel[] {d[1], d[1]}, 1, 1, () -> d[1].state() == Duel.MATCH_OVER, 5);
        is(1, d[1].matchWinner(), "guest is told");
        for (LanDuel n : d) Replay.read(n.replay().toText()).check();
        // The pipe stays dead
        Pair q = new Pair(5);
        LanDuel[] e = match(q, 1);
        play(e, 3, 3, () -> e[0].isOpen() && e[0].game(0).time() > 500, 10);
        q.pipe.dead = true;
        q.pipe.cut();
        play(e, 3, 3, () -> e[0].isWaiting() && e[1].isWaiting(), 8);
        for (LanDuel n : e) n.advance(LanDuel.PATIENCE_MS);
        is(
                "-1 2 -1 2",
                e[0].matchWinner()
                        + " "
                        + e[0].reason()
                        + " "
                        + e[1].matchWinner()
                        + " "
                        + e[1].reason(),
                "nobody wins");
        p.g.close();
        q.g.close();
    }

    static String ask(int port, String s) throws Exception {
        try (Socket k = new Socket("127.0.0.1", port)) {
            k.setSoTimeout(6000);
            k.getOutputStream().write(s.getBytes("UTF-8"));
            return new BufferedReader(new InputStreamReader(k.getInputStream())).readLine();
        } catch (SocketException e) {
            return null;
        }
    }

    static void badInput() throws Exception {
        boolean accept = false;
        int[] withdrawn = {0}, questions = {0};
        LanHost g =
                new LanHost(
                        "W",
                        0,
                        new LanHost.Listener() {
                            public void joinRequest(String n, String a, LanHost.Reply w) {
                                questions[0]++;
                                if (!n.equals("silent")) w.answer(accept);
                            }

                            public void withdrawn() {
                                withdrawn[0]++;
                            }

                            public void connected(Connection v) {}
                        });
        is(null, ask(g.port(), "GET / HTTP/1.1\n"), "foreign program");
        is("NO version", ask(g.port(), "TETRAZEN 2 99 - 0 X\n"), "other rules");
        is(
                "NO version",
                ask(g.port(), "TETRAZEN 9 " + Replay.RULES + " - 0 X\n"),
                "other protocol");
        is("NO declined", ask(g.port(), "TETRAZEN 2 " + Replay.RULES + " - 0 X\n"), "declined");
        is(null, ask(g.port(), String.join("", Collections.nCopies(5000, "x"))), "long line");
        is(1, questions[0], "only real requests");
        Socket s = new Socket("127.0.0.1", g.port());
        s.getOutputStream().write(("TETRAZEN 2 " + Replay.RULES + " - 0 silent\n").getBytes());
        Thread.sleep(300);
        is("NO busy", ask(g.port(), "TETRAZEN 2 " + Replay.RULES + " - 0 Y\n"), "busy");
        s.close();
        for (int i = 0; i < 50 && withdrawn[0] == 0; i++) Thread.sleep(50);
        is(1, withdrawn[0], "withdrawn");
        g.close();
        String[] badInputs = {
            "E 1 5 0L 0L 99999999Z",
            "E 1 100000000 0L",
            "T 1 -5",
            "X",
            "",
            "S 1 1 1 1",
            "E 1 50 0g999",
            "E 1 50 0g3 9999L",
            "Z 1 0",
            "O 1 1,1",
            "E 7 5 0L",
            "T"
        };
        int n = 0;
        for (String b : badInputs) {
            Pair p = new Pair(0);
            LanDuel[] d = match(p, 1);
            play(d, 1, 1, () -> d[0].isOpen() && d[1].isOpen(), 8);
            p.v[1].send(b);
            LanDuel h = d[0];
            for (int i = 0; i < 300 && h.state() != Duel.MATCH_OVER; i++) {
                h.advance(1);
                Thread.sleep(2);
            }
            if (h.reason() == LanDuel.ERROR) n++;
            else System.out.println("accepted: " + b);
            p.g.close();
        }
        is(badInputs.length, n, "nonsense ends the match");
        for (String a :
                new String[] {"192.168.1.5", "192.168.1.5:5000", "pc.local", "[fe80::1]:80", "::1"})
            isTrue(Lan.target(a) != null, a);
        for (String a :
                new String[] {
                    "", " ", "a b", "1.2.3.4:0", "1.2.3.4:99999", "1.2.3.4:x", "http://x/"
                }) isTrue(Lan.target(a) == null, "invalid " + a);
    }

    static void search() throws Exception {
        LanHost g =
                new LanHost(
                        "Living room",
                        0,
                        new LanHost.Listener() {
                            public void joinRequest(String n, String a, LanHost.Reply w) {}

                            public void withdrawn() {}

                            public void connected(Connection v) {}
                        });
        LanGuest.Search s = new LanGuest.Search();
        List<Lan.Target> l = s.list();
        for (int i = 0; i < 200 && l.isEmpty(); i++) {
            Thread.sleep(50);
            l = s.list();
        }
        final int port = g.port();
        isTrue(l.stream().anyMatch(z -> z.name.equals("Living room") && z.port == port), "found");
        g.close();
        Thread.sleep(4000);
        isTrue(s.list().stream().noneMatch(z -> z.port == port), "disappears");
        s.close();
    }
}
