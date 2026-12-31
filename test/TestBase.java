import io.github.maxkax.tetrazen.core.*;

import java.util.*;

/** Counts the checks and sets up boards for the tests. */
public class TestBase {
    static int ok, failed;

    static void is(Object expected, Object actual, String what) {
        if (String.valueOf(expected).equals(String.valueOf(actual))) ok++;
        else {
            failed++;
            System.out.println("FAILED " + what + ": expected " + expected + ", got " + actual);
        }
    }

    static void isTrue(boolean b, String what) {
        is(true, b, what);
    }

    static boolean throwsError(Runnable r) {
        try {
            r.run();
            return false;
        } catch (RuntimeException e) {
            return true;
        }
    }

    static Game with(String sequence, Options o) {
        Game s = new Game(o, new Random(1));
        String[] t = s.toText().split(";");
        return Game.fromText(set(t, sequence), o, new Random(1));
    }

    /** The first letter is the active piece. */
    static String set(String[] t, String sequence) {
        int type = Piece.NAMES.indexOf(sequence.charAt(0));
        t[2] = sequence.substring(1);
        t[4] = "" + type;
        t[7] = "" + (Piece.startY(type) - 1);
        t[14] = "" + 19;
        return String.join(";", t);
    }

    static Options noGravity() {
        Options o = new Options();
        o.noGravity = true;
        return o;
    }

    /** Rows from top to bottom. */
    static void fill(Game s, String... r) {
        for (int i = 0; i < r.length; i++)
            for (int x = 0; x < 10; x++)
                s.board.set(x, r.length - 1 - i, r[i].charAt(x) == '.' ? 0 : 1);
    }

    static class Recorder implements Game.Listener {
        int[] rows = {};
        String title = "", extraText = "";
        int score, full, gone;

        public void pieceGone() {
            gone++;
        }

        public void hardDrop(int a, int b, int c, int d, int e) {}

        public void scored(int[] r, String t, String z, int p) {
            rows = r;
            title = t;
            extraText = z;
            score = p;
        }

        public void boardFull() {
            full++;
        }
    }

    static Recorder clearRows(int n, boolean rest, Game s) {
        Recorder h = new Recorder();
        s.setListener(h);
        String[] r = new String[n + (rest ? 1 : 0)];
        if (rest) r[0] = "#.........";
        for (int i = 0; i < n; i++) r[r.length - 1 - i] = "###.######";
        s.board.clear();
        fill(s, r);
        s.action(Game.ROTATE_CW);
        for (int i = 0; i < 9 && s.x() > 1; i++) s.action(Game.LEFT);
        s.action(Game.HARD);
        s.step(100);
        return h;
    }

    static Game onlyI(Mode m, Options o) {
        Game s = new Game(m, o, new Random(1));
        StringBuilder v = new StringBuilder();
        for (int i = 0; i < 200; i++) v.append('I');
        return Game.fromText(m, set(s.toText().split(";"), v.toString()), o, new Random(1));
    }
}
