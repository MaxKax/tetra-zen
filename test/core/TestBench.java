package io.github.maxkax.tetrazen.core;

import java.util.List;

/** Gives the tests access to parts of the core that aren't public. */
public class TestBench {
    public final Attack a = new Attack(1, Replay.RULES);
    public int placed = 50;

    public static Game game(Mode m, Options o, long seed, int rules) {
        return new Game(m, o, seed, rules);
    }

    public static int strength(int r, int s, boolean k, int c) {
        return Attack.strength(r, s, k, c, 1);
    }

    public static double speed(int z) {
        return Attack.linesPerMs(z);
    }

    public static String text(List<Integer> l) {
        return l.toString();
    }

    public String clearRows(int r, int s) {
        return text(a.lineClear(r, s, false, false, false, 0, placed, 0));
    }

    public List<Integer> perfect(int r) {
        return a.lineClear(r, 0, false, true, false, 0, placed, 0);
    }

    public static boolean isJsonValid(String s) {
        try {
            Json j = new Json(s, 0);
            j.next();
            j.endOfText();
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static String jsonText(String s) {
        return new Json(Json.of(s), 0).text();
    }

    public void receiveAttack(int n) {
        a.receive(n, 0);
    }
}
