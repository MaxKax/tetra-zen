import io.github.maxkax.tetrazen.core.*;

import java.util.*;

public class ScoringTests extends TestBase {
    static void scoring() {
        int[] p = {0, 100, 300, 500, 800};
        for (int lv : new int[] {1, 7}) {
            Options o = new Options();
            o.marathonLevel = lv;
            o.level = 9;
            for (int n = 1; n <= 4; n++)
                is(
                        p[n] * lv,
                        clearRows(n, true, onlyI(Mode.MARATHON, o)).score,
                        "Marathon, level multiplies " + n);
            o.level = lv;
            for (int n = 1; n <= 4; n++) {
                is(p[n], clearRows(n, true, with("IIIIIIII", o)).score, n + " lines");
                if (n == 4)
                    is(800 + 3500, clearRows(4, false, with("IIIIIIII", o)).score, "PC Quad");
            }
        }
        // Perfect clears with 1 to 3 rows: flat I or O
        Options o = noGravity();
        Game s = with("IIJLOSTZ", o);
        Recorder h = new Recorder();
        s.setListener(h);
        fill(s, "###....###");
        s.action(Game.HARD);
        is("3600 PERFECT CLEAR", h.score + " " + h.title, "PC Single");
        s = with("OIJLOSTZ", o);
        h = new Recorder();
        s.setListener(h);
        fill(s, "####..####", "####..####");
        s.action(Game.HARD);
        is(3800, h.score, "PC Double");
        s = with("JIJLOSTZ", o);
        h = new Recorder();
        s.setListener(h);
        fill(s, "####..####", "####.#####", "####.#####");
        s.action(Game.ROTATE_CW);
        s.action(Game.HARD);
        is(4000, h.score, "PC Triple");
        s = with("IIIIIIII", o);
        is(800, clearRows(4, true, s).score, "Quad");
        String sequence = "" + s.b2bRun();
        h = clearRows(4, true, s);
        is("1250 BACK-TO-BACK  COMBO 1", h.score + " " + h.extraText, "B2B");
        sequence += s.b2bRun();
        h = clearRows(4, false, s);
        is(
                1200 + 100 + 3500 + " QUAD  BACK-TO-BACK ×2  COMBO 2",
                h.score + " " + h.extraText,
                "B2B-Quad-PC");
        sequence += s.b2bRun();
        is(100 + 150, clearRows(1, true, s).score, "single breaks B2B, combo 3");
        sequence += s.b2bRun();
        is(800 + 200, clearRows(4, true, s).score, "new B2B");
        sequence += s.b2bRun();
        s.board.clear();
        s.action(Game.HARD);
        s.step(100);
        is(-1, s.combo(), "combo ends");
        isTrue(s.backToBack(), "B2B stays");
        is(1200, clearRows(4, true, s).score, "B2B without combo");
        is("012001", sequence + s.b2bRun(), "length of the B2B chain");
        // A perfect clear keeps the chain, even with one row
        s = with("IIIIIIII", o);
        s.setListener(h = new Recorder());
        fill(s, "###....###");
        s.action(Game.HARD);
        isTrue(s.backToBack(), "PC starts B2B");
        s.step(100);
        is(
                "1250 BACK-TO-BACK  COMBO 1",
                (h = clearRows(4, true, s)).score + " " + h.extraText,
                "B2B after PC");
        // Spins of other pieces: S turns below an overhang and gets stuck
        String[] sWedged = {"##..######", "#..#######"};
        s = with("SSSSSSSS", o);
        h = spin(sWedged, 1, 0, 1, Game.ROTATE_CW, s, "S-Spin");
        is(
                "PERFECT CLEAR S-SPIN DOUBLE 3900",
                h.title + " " + h.extraText + " " + h.score,
                "S-spin like a mini");
        s = with("OIJLOSTZ", o);
        s.action(Game.HARD);
        is(38L, s.score(), "hard drop 19 cells");
        String[] tsd = {"##........", "#...######", "##.#######"};
        s = with("TTTTTTTT", o);
        h = spin(tsd, 1, 1, 0, Game.ROTATE_CW, s, "TSD");
        is("T-SPIN DOUBLE 1200", h.title + " " + h.score, "TSD");
        s = with("TTTTTTTT", o);
        h =
                spin(
                        new String[] {"##........", "#...#####.", "##.#######"},
                        1,
                        1,
                        0,
                        Game.ROTATE_CW,
                        s,
                        "TSS");
        is("T-SPIN SINGLE 800", h.title + " " + h.score, "TSS");
        s = with("TTTTTTTT", o);
        h =
                spin(
                        new String[] {"##........", "#...#####.", "##.######."},
                        1,
                        1,
                        0,
                        Game.ROTATE_CW,
                        s,
                        "TS0");
        is("T-SPIN 400", h.title + " " + h.score, "TS0");
        // Mini: T lies flat, both corners at its back, only one in front
        s = with("TTTTTTTT", o);
        h =
                spin(
                        new String[] {"#.........", "..........", "#.#......."},
                        1,
                        0,
                        0,
                        Game.ROTATE_CCW,
                        s,
                        "Mini0");
        is("MINI T-SPIN 100", h.title + " " + h.score, "Mini 0");
        s = with("TTTTTTTT", o);
        h =
                spin(
                        new String[] {"#.........", "...#######", "#.#......."},
                        1,
                        0,
                        0,
                        Game.ROTATE_CCW,
                        s,
                        "Mini1");
        is("MINI T-SPIN SINGLE 200", h.title + " " + h.score, "Mini 1");
        // Triple with the fifth kick (0 -> R, 1 left, 2 down)
        s = with("TTTTTTTT", o);
        h =
                spin(
                        new String[] {
                            "##........", "#.........", "#.########", "#..#######", "#.########"
                        },
                        0,
                        1,
                        2,
                        Game.ROTATE_CW,
                        s,
                        "TST");
        is("T-SPIN TRIPLE 1600", h.title + " " + h.score, "TST");
        // Exception: the fifth kick counts as full although only one front corner is filled
        s = with("TTTTTTTT", o);
        h =
                spin(
                        new String[] {
                            "##........", "#.........", "#.########", "#..#######", "#..#######"
                        },
                        0,
                        1,
                        2,
                        Game.ROTATE_CW,
                        s,
                        "Kick 5");
        is("T-SPIN DOUBLE 1200", h.title + " " + h.score, "exception kick 5");
        // No T-spin unless the last action was a rotation
        s = with("TTTTTTTT", o);
        h = new Recorder();
        s.setListener(h);
        fill(s, "##...#####");
        s.action(Game.LEFT);
        s.action(Game.HARD);
        is("SINGLE", h.title, "no T-spin");
    }

    static Recorder spin(
            String[] board, int rotation, int x, int y, int rotations, Game s, String what) {
        Recorder h = new Recorder();
        s.setListener(h);
        s.board.clear();
        fill(s, board);
        String[] t = s.toText().split(";");
        t[5] = "" + rotation;
        t[6] = "" + x;
        t[7] = "" + y;
        t[14] = "" + y;
        Game n = Game.fromText(String.join(";", t), s.opt, new Random(1));
        n.setListener(h);
        isTrue(n.action(rotations), what + " rotates");
        n.action(Game.HARD);
        return h;
    }

    static void zen() {
        is(1L, ZenLevel.level(0), "start");
        is(1L, ZenLevel.level(9999), "just before");
        is(2L, ZenLevel.level(10000), "Level 2");
        is(2L, ZenLevel.level(21999), "2 to go");
        is(3L, ZenLevel.level(22000), "Level 3");
        is(2430000L, ZenLevel.levelStart(46), "start of 46");
        is(45L, ZenLevel.level(2429999), "45");
        is(46L, ZenLevel.level(2430000), "46");
        is(46L, ZenLevel.level(2529999), "46 needs 100,000");
        is(47L, ZenLevel.level(2530000), "47");
        for (long l = 1; l < 3000; l++)
            if (ZenLevel.level(ZenLevel.levelStart(l)) != l
                    || l > 1 && ZenLevel.level(ZenLevel.levelStart(l) - 1) != l - 1
                    || ZenLevel.levelStart(l + 1) <= ZenLevel.levelStart(l)) {
                isTrue(false, "limit " + l);
                break;
            }
        isTrue(ZenLevel.level(Long.MAX_VALUE / 2) > 40000000000000L, "no upper limit");
        is(12000L, ZenLevel.missing(10000), "missing");
        isTrue(ZenLevel.fraction(16000) == 0.5f && ZenLevel.fraction(0) == 0, "fraction");
        // The score doesn't depend on speed. Levelling up doesn't change the speed and is reported
        // once
        for (int lv : new int[] {1, 12}) {
            Options o = new Options();
            o.level = lv;
            Game s = with("IIIIIIII", o);
            s.adopt(9900, 77);
            int[] levelUps = {0};
            Recorder h =
                    new Recorder() {
                        public void event(int what) {
                            if (what == Game.LEVEL_UP) levelUps[0]++;
                        }
                    };
            for (int i = 0; i < 2; i++) {
                s.board.clear();
                fill(s, "#.........", "###.######");
                s.setListener(h);
                s.action(Game.ROTATE_CW);
                while (s.x() > 1 && s.action(Game.LEFT)) {}
                s.action(Game.HARD);
                s.step(100);
            }
            is(1, levelUps[0], "one level up");
            is(lv, s.level(), "speed stays");
            is(79, s.lineCount(), "lines keep counting");
            is(2L, ZenLevel.level(s.score()), "level 2 by score");
            long p = s.score();
            s.board.clear();
            for (int r = 0; r < 19; r++) for (int x = 1; x < 10; x++) s.board.set(x, r, 1);
            for (int i = 0; i < 3 && h.full == 0; i++) {
                s.action(Game.HARD);
                s.step(100);
            }
            isTrue(
                    h.full > 0 && s.score() >= p && s.lineCount() == 79 && s.end() == Game.RUNNING,
                    "full board costs nothing");
            Game n = Game.fromText(s.toText(), o, new Random(1));
            is(s.score() + " 79", n.score() + " " + n.lineCount(), "saved score");
            n.setListener(h);
            n.action(Game.HARD);
            is(1, levelUps[0], "no new level up after loading");
            Game fresh = new Game(o, new Random(2));
            fresh.adopt(s.score(), s.lineCount());
            is(
                    s.score() + " 79 true",
                    fresh.score() + " " + fresh.lineCount() + " " + fresh.board.empty(),
                    "new round keeps the progress");
        }
    }
}
