package io.github.maxkax.tetrazen.core;

/**
 * Permanent Zen level, based only on the collected score and without a limit. It doesn't change the
 * speed. The curve is modelled on tetr.io: every level needs a bit more, from level 46 on it stays
 * at 100,000.
 */
public final class ZenLevel {
    private static final long FIRST_LEVEL = 10000, STEP = 2000;
    private static final long CONSTANT_FROM = 46,
            MAX_STEP = FIRST_LEVEL + STEP * (CONSTANT_FROM - 1),
            UNTIL_CONSTANT = levelStart(CONSTANT_FROM);

    private ZenLevel() {}

    public static long levelStart(long level) {
        long n = Math.min(level, CONSTANT_FROM) - 1;
        return n * FIRST_LEVEL
                + STEP * n * (n - 1) / 2
                + Math.max(0, level - CONSTANT_FROM) * MAX_STEP;
    }

    public static long level(long score) {
        if (score >= UNTIL_CONSTANT) return CONSTANT_FROM + (score - UNTIL_CONSTANT) / MAX_STEP;
        long l = 1;
        while (score >= levelStart(l + 1)) l++;
        return l;
    }

    public static long missing(long score) {
        return levelStart(level(score) + 1) - score;
    }

    public static float fraction(long score) {
        long l = level(score), a = levelStart(l);
        return (score - a) / (float) (levelStart(l + 1) - a);
    }
}
