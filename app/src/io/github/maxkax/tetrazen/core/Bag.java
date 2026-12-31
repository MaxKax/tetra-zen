package io.github.maxkax.tetrazen.core;

import java.util.ArrayList;

/** 7-bag: always appends whole shuffled bags. */
public final class Bag {
    private final Rng rng;
    private final ArrayList<Integer> sequence = new ArrayList<>();

    /** Fixed sequence without refill, for training. */
    private final boolean fixed;

    public Bag(long seed) {
        rng = new Rng(seed);
        fixed = false;
        refill();
    }

    public Bag(String fixedSequence) {
        rng = new Rng(0);
        fixed = true;
        fromText(fixedSequence);
    }

    /** State of TETR.IO's generator, 0 = our own. */
    private long tetrio;

    /** Same sequence as TETR.IO for this seed. */
    static Bag tetrio(long seed) {
        Bag b = new Bag(0);
        b.sequence.clear();
        b.tetrio = TetrioGame.rngFrom(seed);
        b.refill();
        return b;
    }

    private Bag(Bag b) {
        tetrio = b.tetrio;
        rng = new Rng(b.rng.state);
        fixed = b.fixed;
        sequence.addAll(b.sequence);
    }

    void set(Bag b) {
        sequence.clear();
        sequence.addAll(b.sequence);
        rng.state = b.rng.state;
        tetrio = b.tetrio;
    }

    Bag copy() {
        return new Bag(this);
    }

    private void refill() {
        while (!fixed && sequence.size() < 7) {
            int[] b = tetrio != 0 ? TetrioGame.BAG.clone() : new int[] {0, 1, 2, 3, 4, 5, 6};
            for (int i = 6; i > 0; i--) {
                int j, t = b[i];
                if (tetrio != 0) {
                    tetrio = TetrioGame.next(tetrio);
                    j = (int) (TetrioGame.nextFraction(tetrio) * (i + 1));
                } else j = rng.below(i + 1);
                b[i] = b[j];
                b[j] = t;
            }
            for (int v : b) sequence.add(v);
        }
    }

    public int nextPiece() {
        int v = sequence.remove(0);
        refill();
        return v;
    }

    /** Piece type, or -1 at the end of a fixed sequence. */
    public int preview(int i) {
        return i < sequence.size() ? sequence.get(i) : -1;
    }

    int size() {
        return sequence.size();
    }

    public boolean empty() {
        return sequence.isEmpty();
    }

    String toText() {
        StringBuilder s = new StringBuilder();
        for (int v : sequence) s.append(Piece.NAMES.charAt(v));
        return fixed
                ? s.toString()
                : s
                        + (tetrio != 0
                                ? ":t" + Long.toHexString(tetrio)
                                : ":" + Long.toHexString(rng.state));
    }

    void fromText(String s) {
        int p = s.indexOf(':');
        if (p >= 0) {
            boolean foreign = s.startsWith("t", p + 1);
            long v = Long.parseUnsignedLong(s.substring(p + (foreign ? 2 : 1)), 16);
            if (foreign && (v <= 0 || v >= 2147483647L)) throw new IllegalArgumentException("bag");
            tetrio = foreign ? v : 0;
            if (!foreign) rng.state = v;
            s = s.substring(0, p);
        }
        sequence.clear();
        for (char c : s.toCharArray()) {
            int v = Piece.NAMES.indexOf(c);
            if (v < 0) throw new IllegalArgumentException("bag");
            sequence.add(v);
        }
        refill();
    }
}
