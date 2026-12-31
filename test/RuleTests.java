import io.github.maxkax.tetrazen.core.*;

import java.util.*;

public class RuleTests extends TestBase {
    // Check the table against the separately documented offsets
    static void srs() {
        int[][][] jl = {
            {{0, 0}, {0, 0}, {0, 0}, {0, 0}, {0, 0}},
            {{0, 0}, {1, 0}, {1, -1}, {0, 2}, {1, 2}},
            {{0, 0}, {0, 0}, {0, 0}, {0, 0}, {0, 0}},
            {{0, 0}, {-1, 0}, {-1, -1}, {0, 2}, {-1, 2}}
        };
        int[][][] ii = {
            {{0, 0}, {-1, 0}, {2, 0}, {-1, 0}, {2, 0}},
            {{-1, 0}, {0, 0}, {0, 0}, {0, 1}, {0, -2}},
            {{-1, 1}, {1, 1}, {-2, 1}, {1, 0}, {-2, 0}},
            {{0, 1}, {0, 1}, {0, 1}, {0, -1}, {0, 2}}
        };
        for (int type : new int[] {0, 1, 2, 4, 5, 6})
            for (int from = 0; from < 4; from++)
                for (int d = 0; d < 2; d++) {
                    int to = (from + (d == 0 ? 1 : 3)) % 4;
                    int[][][] off = type == 0 ? ii : jl;
                    int[] k = Piece.kicks(type, from, d == 0);
                    for (int i = 0; i < 5; i++)
                        for (int a = 0; a < 2; a++)
                            is(
                                    off[from][i][a]
                                            - off[to][i][a]
                                            - off[from][0][a]
                                            + off[to][0][a],
                                    k[2 * i + a],
                                    "Kick "
                                            + Piece.NAMES.charAt(type)
                                            + " "
                                            + from
                                            + ">"
                                            + to
                                            + " test "
                                            + (i + 1));
                }
        is(2, Piece.kicks(Piece.O, 0, true).length, "O has no kicks");
        // Spawn cells: columns and rows (index)
        String[] start = {
            "3,20 4,20 5,20 6,20",
            "3,20 3,21 4,20 5,20",
            "3,20 4,20 5,20 5,21",
            "4,20 4,21 5,20 5,21",
            "3,20 4,20 4,21 5,21",
            "3,20 4,20 4,21 5,20",
            "3,21 4,20 4,21 5,20"
        };
        for (int t = 0; t < 7; t++) {
            int[] c = Piece.cellsOf(t, 0);
            TreeSet<String> m = new TreeSet<>();
            for (int i = 0; i < 8; i += 2) m.add((3 + c[i]) + "," + (Piece.startY(t) + c[i + 1]));
            is(start[t], String.join(" ", m), "spawn " + Piece.NAMES.charAt(t));
            Game s = with(Piece.NAMES.charAt(t) + "IJLOSTZ", noGravity());
            for (int r = 1; r <= 4; r++) {
                s.action(Game.ROTATE_CW);
                if (t != 3) is(r % 4, s.rotation(), "rotation");
            }
            is(3, s.x(), "four rotations x");
            int y = s.y();
            s.action(Game.ROTATE_180);
            is(t == 3 ? s.rotation() : 2, s.rotation(), "180");
            is(y, s.y(), "180 y");
        }
        // Upright I (rotation R) in a narrow shaft: a 180 must not change anything
        Game s = with("IIJLOSTZ", noGravity());
        s.action(Game.ROTATE_CW);
        for (int r = 0; r < 25; r++) for (int x = 0; x < 10; x++) if (x != 5) s.board.set(x, r, 1);
        int x = s.x(), y = s.y();
        isTrue(!s.action(Game.ROTATE_180), "180 blocked");
        is("1 " + x + " " + y, s.rotation() + " " + s.x() + " " + s.y(), "180 has no effect");
    }

    static void movement() {
        Bag b = new Bag(5);
        for (int i = 0; i < 1000; i++) {
            Set<Integer> m = new HashSet<>();
            for (int k = 0; k < 7; k++) m.add(b.nextPiece());
            is(7, m.size(), "bag");
        }
        // Speed curve against the wiki table (G at 60 frames)
        double[] g = {
            0.01667, 0.021017, 0.026977, 0.035256, 0.04693, 0.06361, 0.0879, 0.1236, 0.1775, 0.2598,
            0.388, 0.59, 0.92, 1.46, 2.36, 3.91, 6.61, 11.43, 20.23, 36.6
        };
        for (int l = 1; l <= 20; l++) {
            double w = 1 / Game.secondsPerRow(l) / 60;
            isTrue(Math.abs(w - g[l - 1]) / g[l - 1] < 0.006, "speed " + l + " " + w);
        }
        // The first cell falls right after the start
        Options o = new Options();
        Game s = new Game(o, new Random(2));
        is(Piece.startY(s.type()) - 1, s.y(), "one cell at once");
        int y = s.y();
        s.step(998);
        is(y, s.y(), "before 1 s");
        s.step(4);
        is(y - 1, s.y(), "after 1 s");
        s.setSoftDrop(true);
        s.step(502);
        isTrue(Math.abs(y - 11 - s.y()) <= 1, "Soft Drop 20x");
        is((long) (y - 1 - s.y()), s.score(), "soft drop score");
        // Straight to the floor without locking
        o = noGravity();
        o.softDrop = 0;
        s = with("TIJLOSTZ", o);
        s.setSoftDrop(true);
        s.step(1);
        is(-1, s.y(), "instant soft drop");
        isTrue(s.active(), "soft drop doesn't lock");
        s.step(498);
        isTrue(s.active(), "499 ms");
        s.step(1);
        isTrue(!s.active(), "500 ms locked");
        s.setSoftDrop(false);
        s.step(99);
        isTrue(!s.active(), "delay 99");
        s.step(1);
        isTrue(s.active(), "delay 100");
        is(Piece.I, s.type(), "next piece");
        // 15 extensions
        s = with("OIJLOSTZ", o);
        s.setSoftDrop(true);
        s.step(1);
        s.setSoftDrop(false);
        for (int i = 0; i < 15; i++) {
            s.step(400);
            s.action(i % 2 == 0 ? Game.LEFT : Game.RIGHT);
        }
        s.step(400);
        isTrue(s.active(), "still there after 15");
        s.action(Game.LEFT);
        s.step(99);
        isTrue(s.active(), "16th has no effect a");
        s.step(1);
        isTrue(!s.active(), "16th has no effect b");
        // A lower row resets the counter
        s = with("OIJLOSTZ", o);
        fill(s, "....##....", "....##....", "....##....");
        s.setSoftDrop(true);
        s.step(1);
        for (int i = 0; i < 20; i++) s.action(i % 2 == 0 ? Game.LEFT : Game.RIGHT);
        s.action(Game.LEFT);
        s.action(Game.LEFT);
        s.step(1);
        isTrue(s.active(), "lower: not locked at once");
        is(-1, s.y(), "lower");
        s.step(498);
        isTrue(s.active(), "lower: new time");
        s.step(1);
        isTrue(!s.active(), "lower: locked");
        // Used up, in the air, lands on a row that isn't lower: locks at once
        s = with("TIJLOSTZ", o);
        s.setSoftDrop(true);
        s.step(1);
        s.setSoftDrop(false);
        for (int i = 0; i < 16; i++) s.action(Game.ROTATE_CW);
        s.setSoftDrop(true);
        s.step(2);
        s.setSoftDrop(false);
        isTrue(!s.active() || s.y() == -1, "used up");
        s = with("TIJLOSTZ", o);
        s.action(Game.ROTATE_CW);
        isTrue(s.action(Game.HOLD), "Hold 1");
        is(Piece.I, s.type(), "hold brings next");
        isTrue(!s.action(Game.HOLD), "hold blocked");
        s.action(Game.HARD);
        s.step(100);
        is(Piece.J, s.type(), "J");
        isTrue(s.action(Game.HOLD), "Hold 2");
        is(Piece.T, s.type(), "swap");
        is(0, s.rotation(), "swap rotation");
        is(Piece.startY(5) - 1, s.y(), "swap at the top");
        // Input during the spawn delay
        s = with("TTJLOSTZ", o);
        s.action(Game.HARD);
        s.action(Game.ROTATE_CW);
        s.action(Game.LEFT);
        s.step(100);
        is("1 2", s.rotation() + " " + s.x(), "buffered");
        s = with("TTJLOSTZ", o);
        s.setDirection(-1);
        is(2, s.x(), "at once");
        s.step(166);
        is(2, s.x(), "DAS");
        s.step(1);
        is(1, s.x(), "DAS end");
        s.step(33);
        is(0, s.x(), "ARR");
        o.arr = 0;
        s = with("TTJLOSTZ", o);
        s.setDirection(1);
        s.step(167);
        is(7, s.x(), "ARR 0");
        Recorder h = new Recorder();
        o = noGravity();
        s = with("OOJLOSTZ", o);
        s.setListener(h);
        for (int r = 0; r < 18; r++) for (int x = 1; x < 10; x++) s.board.set(x, r, 1);
        s.action(Game.HARD);
        is(0, h.full, "partly visible is no lock out");
        s.step(100);
        is(0, h.full, "still room");
        s.action(Game.HARD);
        is(1, h.full, "Lock Out");
        isTrue(s.board.empty(), "cleared");
        h = new Recorder();
        s = with("OOJLOSTZ", o);
        s.setListener(h);
        for (int r = 0; r < 19; r++) for (int x = 1; x < 10; x++) s.board.set(x, r, 1);
        s.action(Game.HARD);
        is(0, h.full, "half above");
        s.step(100);
        is(1, h.full, "Block Out");
        isTrue(s.active(), "goes on");
        is(18, s.y(), "piece stays");
        String t = s.toText();
        Game r = Game.fromText(t, o, new Random(9));
        is(t, r.toText(), "save");
        try {
            Game.fromText("1;broken", o, new Random());
            isTrue(false, "broken");
        } catch (RuntimeException e) {
            ok++;
        }
    }

    /**
     * Top edge: above a high stack the new piece can still move, and there are only two ways to
     * lose.
     */
    static void topEdge() {
        int[] actions = {Game.LEFT, Game.RIGHT, Game.ROTATE_CW, Game.ROTATE_CCW};
        for (int type = 0; type < 7; type++)
            for (int a = 0; a < 4; a++) {
                // Middle full up to the edge, room outside. The new piece comes from hold and lies
                // on the stack at once
                String where = Piece.NAMES.charAt(type) + " above a full board, action " + a;
                Game s =
                        with(
                                (type == 0 ? "O" : "I") + Piece.NAMES.charAt(type) + "OT",
                                new Options());
                stackUp(s, "eekkkkkkee");
                s.action(Game.HOLD);
                is(type + " " + Game.RUNNING, s.type() + " " + s.end(), where + " is there");
                is(s.y(), s.ghostY(), where + " on the ground");
                s.step(450);
                is(0, s.placed(), where + " still free");
                int x = s.x(), rotation = s.rotation();
                isTrue(s.action(actions[a]), where);
                if (a < 2) is(x + (a == 0 ? -1 : 1), s.x(), where + " shifted");
                else if (type != Piece.O) isTrue(rotation != s.rotation(), where + " rotated");
                s.step(450);
                is(0, s.placed(), where + " extended");
                if (type != Piece.O && a < 2) s.action(Game.ROTATE_CW);
                for (int i = 0; i < 9; i++) s.action(a % 2 == 0 ? Game.LEFT : Game.RIGHT);
                s.action(Game.HARD);
                is("1 " + Game.RUNNING, s.placed() + " " + s.end(), where + ", placed outside");
            }
        // Completely above: lost, in VS only since rules version 3. Zen just clears the board
        for (Mode m : new Mode[] {Mode.LINES40, Mode.BLITZ, Mode.MARATHON, Mode.VS, Mode.ZEN})
            for (int rules = 2; rules <= 3; rules++)
                for (int seed = 0; seed < 8; seed++) {
                    String where = m + ", rules " + rules;
                    Game s = TestBench.game(m, noGravity(), seed, rules);
                    stackUp(s, "kkkkkkk880");
                    s.action(Game.HOLD);
                    if (s.type() == Piece.I) continue;
                    Recorder h = new Recorder();
                    s.setListener(h);
                    for (int i = 0; i < 9; i++) s.action(Game.LEFT);
                    s.action(Game.HARD);
                    s.step(200);
                    boolean goOn = m == Mode.ZEN || m == Mode.VS && rules == 2;
                    is(
                            "1 " + (goOn ? Game.RUNNING : Game.FULL),
                            s.placed() + " " + s.end(),
                            where + " completely above");
                    if (m == Mode.ZEN) is("1 true", h.full + " " + s.board.empty(), "Zen clears");
                }
        // Spawn position blocked
        for (Mode m : new Mode[] {Mode.MARATHON, Mode.VS}) {
            Game s = TestBench.game(m, noGravity(), 5, 3);
            stackUp(s, "00lmmmm000");
            s.action(Game.HOLD);
            is(Game.FULL, s.end(), m + ": spawn blocked");
        }
        // Partly above is allowed
        Game s = with("IOOOO", noGravity());
        stackUp(s, "hhhaaaaaa0");
        s.action(Game.ROTATE_CCW);
        for (int i = 0; i < 9; i++) s.action(Game.LEFT);
        s.action(Game.HARD);
        is("1 " + Game.RUNNING, s.placed() + " " + s.end(), "only sticks out");
        isTrue(s.board.value(0, 20) != 0, "I stands above the edge");
        // Completely above but with a clear: row 21 lacks only the first two columns
        String[] t = new Game(noGravity(), new Random(1)).toText().split(";");
        set(t, "OTTT");
        t[2] = "TTT";
        t[4] = "" + Piece.O;
        t[6] = "-1";
        t[7] = "21";
        s = Game.fromText(Mode.MARATHON, String.join(";", t), noGravity(), new Random(1));
        stackUp(s, "kkkkkkkkkk");
        for (int y = 0; y < 20; y++) s.board.set(9, y, 0);
        for (int x = 2; x < 10; x++) s.board.set(x, 20, 1);
        s.action(Game.HARD);
        is(
                "1 1 " + Game.RUNNING,
                s.placed() + " " + s.lastRows() + " " + s.end(),
                "clear above the edge saves");
    }

    /** Columns of the given heights, one digit each from "0123456789abcdefghijklmn". */
    static void stackUp(Game s, String heights) {
        for (int x = 0; x < 10; x++)
            for (int y = 0; y < Board.HEIGHT; y++)
                s.board.set(
                        x, y, y < "0123456789abcdefghijklmn".indexOf(heights.charAt(x)) ? 1 : 0);
    }

    static void modes() {
        Options o = new Options();
        o.noGravity = true;
        o.level = 9;
        o.marathonLevel = 4;
        Game s = onlyI(Mode.LINES40, o);
        is(1, s.level(), "40L level 1 despite the Zen setting");
        quads(s, 9);
        is("36 0", s.lineCount() + " " + s.end(), "36 lines");
        int z = s.time();
        is(900, z, "clock runs");
        quads(s, 1);
        is("40 1", s.lineCount() + " " + s.end(), "40 lines = goal");
        z = s.time();
        s.step(500);
        is(z, s.time(), "clock stops at the goal");
        isTrue(!s.action(Game.HARD), "no input after the end");
        s = new Game(Mode.LINES40, o, new Random(3));
        int y = s.y();
        s.step(1002);
        is(y - 1, s.y(), "40L has gravity");
        s = onlyI(Mode.BLITZ, o);
        int[] expected = {1, 2, 3, 3, 4, 4, 5, 5, 6}; // after 0,4,8..32 lines
        expected = new int[] {1, 2, 3, 3, 4, 4, 5, 5, 5, 6};
        for (int i = 0; i < 10; i++) {
            is(expected[i], s.level(), "Blitz level after " + s.lineCount());
            quads(s, 1);
        }
        s = new Game(Mode.BLITZ, o, new Random(4));
        for (int i = 0; i < 1199; i++) {
            s.board.clear();
            s.step(100);
        }
        is(0, s.end(), "Blitz running");
        s.board.clear();
        s.step(100);
        is("1 120000", s.end() + " " + s.time(), "Blitz 2 minutes");
        s = onlyI(Mode.MARATHON, o);
        is(4, s.level(), "start level");
        o.marathonLevel = 7;
        is(4, s.level(), "start level stays");
        for (int i = 0; i < 40 && s.end() == 0; i++) clearRows(4, true, s);
        is("152 1 19", s.lineCount() + " " + s.end() + " " + s.level(), "Marathon goal");
        String t = s.toText();
        s = Game.fromText(Mode.MARATHON, t, o, new Random(2));
        is(t, s.toText(), "save Marathon");
        s.continueEndless();
        s.step(100);
        clearRows(4, true, s);
        is(
                "156 0 true 19",
                s.lineCount() + " " + s.end() + " " + s.endless() + " " + s.level(),
                "endless");
        s = new Game(Mode.MARATHON, o, new Random(1));
        for (int i = 0; i < 60; i++) {
            s.action(Game.HARD);
            s.step(100);
        }
        is(2, s.end(), "full = over");
        isTrue(!s.board.empty(), "board stays");
        String[] old = s.toText().split(";");
        old[0] = "2";
        isTrue(
                throwsError(() -> Game.fromText(String.join(";", old), o, new Random())),
                "unknown version of a saved round");
        HighScores b = new HighScores(Mode.LINES40, null);
        is(1, b.insertScore(50), "1.");
        is(1, b.insertScore(40), "better");
        is(3, b.insertScore(60), "3.");
        b.insertScore(70);
        b.insertScore(80);
        is(0, b.insertScore(90), "not listed");
        is(2, b.insertScore(45), "2.");
        is("40;45;50;60;70", b.toText(), "list");
        b = new HighScores(Mode.BLITZ, "300;x;100");
        is(2, b.insertScore(200), "score descending");
        is("300;200;100", b.toText(), "text");
    }

    static void quads(Game s, int factor) {
        for (int i = 0; i < factor; i++) {
            Recorder h = clearRows(4, true, s);
            if (s.end() != 0) return;
        }
    }

    static void keys() {
        KeyBindings b = new KeyBindings(false, null);
        is("[21]", b.keysFor(KeyBindings.LEFT), "left");
        is(KeyBindings.CW, b.action(19), "up rotates");
        is(-1, b.action(999), "unbound");
        b.set(48, KeyBindings.LEFT);
        is("[21, 48]", b.keysFor(KeyBindings.LEFT), "two keys");
        b.set(21, KeyBindings.HOLD);
        is("[48]", b.keysFor(KeyBindings.LEFT), "key moves");
        is(b.toText(), new KeyBindings(false, b.toText()).toText(), "save");
        b.clear(KeyBindings.LEFT);
        is("[]", b.keysFor(KeyBindings.LEFT), "clear");
        b.defaults();
        is(new KeyBindings(false, null).toText(), b.toText(), "default");
        is(
                new KeyBindings(true, null).toText(),
                new KeyBindings(true, "broken").toText(),
                "broken");
        is(KeyBindings.HARD, new KeyBindings(true, null).action(19), "D-pad up");
        for (boolean c : new boolean[] {false, true})
            for (int a = 0; a < KeyBindings.ACTIONS; a++)
                isTrue(!new KeyBindings(c, null).keysFor(a).isEmpty(), "bound " + a);
    }

    static void randomPlay() {
        long end = System.currentTimeMillis() + 15000;
        int pieces = 0, games = 0;
        final int[] full = {0};
        while (System.currentTimeMillis() < end && games < 400) {
            Random r = new Random(games++);
            Options o = new Options();
            o.level = 1 + r.nextInt(20);
            o.noGravity = r.nextInt(4) == 0;
            o.softDrop = r.nextInt(3) * 20;
            o.pauseMs = r.nextInt(2) * 100;
            o.arr = r.nextInt(2) * 33;
            Game s = new Game(o, r);
            Recorder h = new Recorder();
            s.setListener(h);
            for (int i = 0; i < 4000; i++) {
                int a = r.nextInt(12);
                if (a < 7) s.action(a);
                else if (a == 7) s.setSoftDrop(r.nextBoolean());
                else if (a == 8) s.setDirection(r.nextInt(3) - 1);
                s.step(r.nextInt(40));
                if (s.active() && !s.board.fits(s.type(), s.rotation(), s.x(), s.y())) {
                    isTrue(false, "piece overlaps, game " + games);
                    return;
                }
                for (int y = 0; y < 40; y++) {
                    boolean whole = true;
                    for (int x = 0; x < 10; x++) whole &= s.board.value(x, y) != 0;
                    if (whole) {
                        isTrue(false, "full row left");
                        return;
                    }
                }
                if (i % 500 == 0) {
                    String t = s.toText();
                    if (!t.equals(Game.fromText(t, o, r).toText())) {
                        isTrue(false, "save");
                        return;
                    }
                }
            }
            pieces += h.gone;
            full[0] += h.full;
        }
        isTrue(pieces > 20000, "enough pieces");
        System.out.println(games + " games, " + pieces + " pieces, " + full[0] + "x board full");
    }
}
