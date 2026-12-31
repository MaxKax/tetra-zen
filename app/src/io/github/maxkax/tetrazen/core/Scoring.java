package io.github.maxkax.tetrazen.core;

/** Scores like TETR.IO, plus combo and back-to-back. Older replays still get their old scores. */
public final class Scoring {
    public static final int NO_SPIN = 0, MINI = 1, FULL = 2;
    private static final int[] LINES = {0, 100, 300, 500, 800};
    private static final int[] TSPIN = {400, 800, 1200, 1600};
    private static final int[] TMINI = {100, 200, 400, 800};
    private static final int PERFECT = 3500;

    /** Up to rules version 1. */
    private static final int[] PERFECT_OLD = {0, 800, 1200, 1800, 2000};

    private static final String[] COUNT = {"", "SINGLE", "DOUBLE", "TRIPLE", "QUAD"};

    static final String PERFECT_TITLE = "PERFECT CLEAR";

    long score;
    int combo = -1;
    boolean b2b;
    int b2bRun;

    public String title = "", extraText = "";

    /** Clear without the perfect clear, for example "T-SPIN DOUBLE". */
    String kind = "";

    static String kind(int rows, int spin) {
        return ((spin == FULL ? "T-SPIN " : spin == MINI ? "MINI T-SPIN " : "") + COUNT[rows])
                .trim();
    }

    /**
     * level is the level before the clear. withDifficult: the clear keeps the chain although it is
     * neither a spin nor a quad. Returns the score of this action.
     */
    int evaluate(int rows, int spin, boolean perfect, int level, boolean withDifficult, int rules) {
        int p = spin == FULL ? TSPIN[rows] : spin == MINI ? TMINI[rows] : LINES[rows];
        title = kind = kind(rows, spin);
        extraText = "";
        if (rows > 0) {
            boolean difficult = rows == 4 || spin != NO_SPIN || withDifficult,
                    chain = difficult && b2b;
            b2b = difficult;
            b2bRun = chain ? b2bRun + 1 : 0;
            if (chain) {
                p = p * 3 / 2;
                extraText = "BACK-TO-BACK" + (b2bRun > 1 ? " ×" + b2bRun : "");
            }
            combo++;
            if (combo > 0) {
                p += 50 * combo;
                extraText += (extraText.isEmpty() ? "" : "  ") + "COMBO " + combo;
            }
            if (perfect) {
                p += rules > 1 ? PERFECT : rows == 4 && chain ? 3200 : PERFECT_OLD[rows];
                extraText = title + (extraText.isEmpty() ? "" : "  " + extraText);
                title = PERFECT_TITLE;
            }
        } else combo = -1;
        p *= level;
        score += p;
        return p;
    }

    Scoring copy() {
        Scoring w = new Scoring();
        w.score = score;
        w.combo = combo;
        w.b2b = b2b;
        w.b2bRun = b2bRun;
        w.title = title;
        w.extraText = extraText;
        w.kind = kind;
        return w;
    }

    void clearChain() {
        combo = -1;
        b2b = false;
        b2bRun = 0;
    }
}
