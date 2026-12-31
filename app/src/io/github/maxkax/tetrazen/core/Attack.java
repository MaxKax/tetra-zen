package io.github.maxkax.tetrazen.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Garbage in VS, following the rules of Tetra League (season 2). All numbers are at the top. The
 * speed-up and the strength increase are our own values.
 */
public final class Attack {
    static final int[] LINES = {0, 0, 1, 2, 4}, MINI = {0, 0, 1, 2}, TSPIN = {0, 2, 4, 6};
    static final int PERFECT = 5;

    /** How long an attack travels, and how many rows arrive at once at most. */
    static final int TRAVEL_MS = 333, MAX_ARRIVING = 8;

    /** During the first pieces an attack cancels twice as much. */
    static final int OPENER_PIECES = 14;

    /** The surge starts charging at this chain length. */
    static final int SURGE_FROM = 4;

    /**
     * Rows per second at the start, increase per second after two minutes, more strength after
     * three minutes.
     */
    private static final double SPEED = 1.2, SPEED_INCREASE = 0.21, STRENGTH_INCREASE = 0.008;

    private static final int SPEED_START_MS = 120000, STRENGTH_START_MS = 180000;
    public static final int MAX_AT_ONCE = 200;

    /** Incoming rows: count, arrival time, hole column. */
    private final ArrayList<int[]> incoming = new ArrayList<>();

    private final Rng rng;
    private final long seed;

    /** Rules version, see Replay.RULES. */
    private final int rules;

    private int lastHole = -1, chain, sent, generated;

    Attack(long seed, int rules) {
        this.rules = rules;
        this.seed = seed;
        rng = new Rng(seed ^ 0x5EED5EED5EEDL);
    }

    Attack copy() {
        Attack a = new Attack(seed, rules);
        a.rng.state = rng.state;
        for (int[] i : incoming) a.incoming.add(i.clone());
        a.lastHole = lastHole;
        a.chain = chain;
        a.sent = sent;
        a.generated = generated;
        return a;
    }

    static double linesPerMs(int time) {
        return (SPEED + Math.max(0, time - SPEED_START_MS) / 1000.0 * SPEED_INCREASE) / 1000;
    }

    static double strength(int time) {
        return 1 + Math.max(0, time - STRENGTH_START_MS) / 1000.0 * STRENGTH_INCREASE;
    }

    /** Length of the back-to-back chain, 1 from the second difficult clear on. */
    public int chain() {
        return Math.max(0, chain - 1);
    }

    int rawChain() {
        return chain;
    }

    /** Rows sent when the chain breaks. */
    public int surge() {
        return chain() >= SURGE_FROM ? chain() : 0;
    }

    public int pending() {
        int n = 0;
        for (int[] a : incoming) n += a[0];
        return n;
    }

    /** Rows that arrive with the next piece unless it clears a line. */
    public int ready(int time) {
        int n = 0;
        for (int[] a : incoming) if (a[1] <= time) n += a[0];
        return Math.min(n, MAX_ARRIVING);
    }

    public int sent() {
        return sent;
    }

    /** All generated rows, including those used for cancelling. */
    public int generated() {
        return generated;
    }

    /** State from a TETR.IO replay. Rows still to come get new holes. */
    void adopt(TetrioGame t) {
        incoming.clear();
        rng.state = seed ^ 0x5EED5EED5EEDL;
        lastHole = t.hole;
        for (long[] a : t.incoming) {
            receive((int) a[1], 0);
            // Rows not confirmed yet count from now on.
            incoming.get(incoming.size() - 1)[1] =
                    (int) (Math.min(a[0], t.frame) * 50 / 3) + TRAVEL_MS;
        }
        chain = t.chain + 1;
        sent = t.sent;
        generated = t.generated;
    }

    void receive(int rows, int time) {
        // As in Tetra League, the same column may come twice.
        boolean same = rules > 1 || lastHole < 0;
        int l = rng.below(same ? Board.WIDTH : Board.WIDTH - 1);
        if (!same && l >= lastHole) l++;
        lastHole = l;
        incoming.add(new int[] {rows, time + TRAVEL_MS, l});
    }

    /** Attack without strength increase and surge, combo counts from 0. */
    static int strength(int rows, int spin, boolean chain, int combo, double factor) {
        return strength(rows, spin, chain, combo, factor, 0);
    }

    private static int strength(
            int rows, int spin, boolean chain, int combo, double factor, int extra) {
        double a =
                spin == Scoring.FULL
                        ? TSPIN[rows]
                        : spin == Scoring.MINI ? MINI[rows] : LINES[rows];
        if (chain) a++;
        if (combo > 0) a *= 1 + 0.25 * combo;
        if (combo > 1) a = Math.max(a, StrictMath.log1p(1.25 * combo));
        return (int) (a * factor + extra);
    }

    /**
     * Scores a clear and returns the attacks left after cancelling. gray: a garbage row was
     * cleared.
     */
    List<Integer> lineClear(
            int rows,
            int spin,
            boolean allSpin,
            boolean perfect,
            boolean gray,
            int combo,
            int placed,
            int time) {
        boolean difficult = rows == 4 || spin != Scoring.NO_SPIN || allSpin || perfect;
        List<Integer> result = new ArrayList<>();
        if (difficult) chain++;
        double factor = strength(time);
        int extra = rules > 1 && gray && (rows == 4 || spin != Scoring.NO_SPIN) ? 1 : 0;
        result.add(strength(rows, spin, difficult && chain > 1, combo, factor, extra));
        if (perfect) result.add((int) (PERFECT * factor));
        if (!difficult) {
            int v = surge();
            if (rules > 1) {
                // The surge is sent before the clear itself.
                v = (int) (v * factor);
                int third = (int) Math.floor(v / 3.0 + 0.5);
                result.addAll(0, List.of(third, third, v - 2 * third));
            } else for (int i = 0; i < 3 && v > 0; i++) result.add((v + 2 - i) / 3);
            chain = 0;
        }
        List<Integer> rest = new ArrayList<>();
        for (int n : result) {
            generated += n;
            n = cancelGarbage(n, placed);
            if (n > 0) {
                rest.add(n);
                sent += n;
            }
        }
        return rest;
    }

    private int cancelGarbage(int n, int placed) {
        int extra = placed <= OPENER_PIECES && pending() >= sent ? n : 0;
        while (!incoming.isEmpty() && n + extra > 0) {
            if (--incoming.get(0)[0] == 0) incoming.remove(0);
            if (extra > 0) extra--;
            else n--;
        }
        return n;
    }

    /** Holes of the rows entering the board now, first to last. */
    int[] take(int time) {
        int[] l = new int[ready(time)];
        for (int i = 0; i < l.length; ) {
            int[] a = incoming.get(0);
            l[i++] = a[2];
            if (--a[0] == 0) incoming.remove(0);
        }
        return l;
    }
}
