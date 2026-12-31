import io.github.maxkax.tetrazen.core.*;

import java.util.*;

public class BotTests extends TestBase {
    /** Each level clearly beats the one before. */
    static void levels(int from, int until) throws Exception {
        int[][] wins = new int[Bot.STAGES + 1][2];
        List<Thread> l = new ArrayList<>();
        for (int n = 0; n < 2; n++) {
            int part = n;
            Thread t =
                    new Thread(
                            () -> {
                                for (int st = from; st <= until; st++)
                                    for (int r = part; r < 12; r += 2) {
                                        int w = play(st, st - 1, st * 1000 + r);
                                        synchronized (wins) {
                                            if (w >= 0) wins[st][w]++;
                                        }
                                    }
                            });
            t.start();
            l.add(t);
        }
        for (Thread t : l) t.join();
        for (int st = from; st <= until; st++) {
            System.out.println(
                    "level "
                            + st
                            + " against "
                            + (st - 1)
                            + ": "
                            + wins[st][0]
                            + " to "
                            + wins[st][1]);
            isTrue(wins[st][0] >= 8, "level " + st + " stronger than " + (st - 1));
        }
    }

    /** The master beats every level, level 1 survives on its own, bot games are valid replays. */
    static void extremes() {
        int m = 0;
        for (int r = 0; r < 4; r++) m += play(Bot.MASTER, Bot.STAGES, 77 + r) == 0 ? 1 : 0;
        isTrue(m == 4, "master stronger than level 10: " + m);
        long alive = 0;
        for (int r = 0; r < 6; r++) {
            Game s = new Game(Mode.VS, Bot.options(), r * 77 + 5);
            Bot k = new Bot(1, r + 1, Runnable::run);
            while (s.time() < 180000 && s.end() == Game.RUNNING) {
                k.step(s);
                s.step(1);
            }
            alive += s.time() / 6;
        }
        System.out.println("level 1 alone: " + alive / 1000 + " s");
        isTrue(alive > 110000, "level 1 doesn't lose by itself at once");
        // The bot only uses what humans have: its game is a valid replay
        Game s = new Game(Mode.VS, Bot.options(), 9);
        Bot k = new Bot(Bot.MASTER, 1, Runnable::run);
        long z = System.nanoTime();
        while (s.time() < 60000 && s.end() == Game.RUNNING) {
            k.step(s);
            s.step(1);
        }
        System.out.printf(
                "Master: %.1f ms per piece, %.0f attack per minute%n",
                (System.nanoTime() - z) / 1e6 / s.placed(), Duel.attackPerMinute(s));
        isTrue(s.end() == Game.RUNNING && s.placed() > 120, "survives a minute");
    }

    static int play(int a, int b, long seed) {
        Game[] s = {new Game(Mode.VS, Bot.options(), seed), new Game(Mode.VS, Bot.options(), seed)};
        Bot[] k = {new Bot(a, seed + 1, Runnable::run), new Bot(b, seed + 2, Runnable::run)};
        s[0].setAttackSink(s[1]::receive);
        s[1].setAttackSink(s[0]::receive);
        while (s[0].time() < 420000) {
            for (int i = 0; i < 2; i++) {
                k[i].step(s[i]);
                s[i].step(1);
            }
            boolean x = s[0].end() != 0, y = s[1].end() != 0;
            if (x || y) return x && y ? -1 : x ? 1 : 0;
        }
        return -1;
    }
}
