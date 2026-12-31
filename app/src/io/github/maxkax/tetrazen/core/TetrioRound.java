package io.github.maxkax.tetrazen.core;

import java.util.Arrays;
import java.util.List;

/** One board from a TETR.IO replay: rules and inputs as they are in the file. */
final class TetrioRound {
    /** Numbers and switches (0 or 1), with the value TETR.IO assumes if there is none. */
    static final String[] NAMES = {
        "seed",
        "g",
        "gincrease",
        "gmargin",
        "gravitymay20g",
        "garbagespeed",
        "garbagemultiplier",
        "garbagemargin",
        "garbageincrease",
        "garbagecap",
        "garbagecapincrease",
        "garbagecapmargin",
        "garbagecapmax",
        "garbagespecialbonus",
        "openerphase",
        "messiness_change",
        "messiness_inner",
        "messiness_nosame",
        "messiness_timeout",
        "b2bchaining",
        "b2bcharging",
        "b2bcharge_at",
        "b2bcharge_base",
        "allclears",
        "allclear_garbage",
        "allclear_b2b",
        "allow180",
        "clutch",
        "locktime",
        "lockresets",
        "levels",
        "levelgbase",
        "levelgspeed",
        "arr",
        "das",
        "dcd",
        "sdf",
        "safelock",
        "cancel",
        "may20g"
    };

    static final int SEED = 0,
            G = 1,
            G_INCREASE = 2,
            G_START = 3,
            G20 = 4,
            TRAVEL = 5,
            FACTOR = 6,
            FACTOR_START = 7,
            FACTOR_INCREASE = 8,
            CAP = 9,
            CAP_INCREASE = 10,
            CAP_START = 11,
            CAP_MAX = 12,
            EXTRA = 13,
            OPENER_PIECES = 14,
            HOLE_CHANGE = 15,
            PASSTHROUGH_CONFIRM = 16,
            CHANGED = 17,
            HOLE_CHANGE_WITHIN = 18,
            CHAIN = 19,
            SURGE = 20,
            SURGE_FROM = 21,
            SURGE_INCREASE = 22,
            PERFECT = 23,
            PERFECT_LINES = 24,
            PERFECT_CHAIN = 25,
            ROTATE_180_ALLOWED = 26,
            CLUTCH = 27,
            LOCK_TIME = 28,
            LOCK_RESETS = 29,
            LEVEL = 30,
            LEVEL_BASE = 31,
            LEVEL_STEP = 32,
            ARR = 33,
            DAS = 34,
            DCD = 35,
            SDF = 36,
            SAFE_LOCK = 37,
            CANCEL_SHIFT = 38,
            INSTANT_SOFT = 39;
    private static final double[] DEFAULTS = {
        0, 0.02, 0, 0, 1, 20, 1, 10800, 0.008, 8, 0, 0, 40, 0, 0, 1, 0, 0, 0, 0, 0, 4, 3, 1, 10, 0,
        1, 1, 30, 15, 0, 0.8, 0.007, 2, 10, 0, 6, 1, 0, 0
    };
    static final String[] WORDS = {
        "spinbonuses", "kickset", "passthrough", "roundmode", "irs", "ihs"
    };
    static final int SPINS = 0, KICKS = 1, PASSTHROUGH = 2, ROUNDS = 3, IRS = 4, IHS = 5;
    private static final String[] WORD_DEFAULTS = {"T-spins", "SRS+", "zero", "down", "off", "off"};
    private static final List<List<String>> ALLOWED =
            List.of(
                    List.of(
                            "none",
                            "T-spins",
                            "T-spins+",
                            "all",
                            "all+",
                            "all-mini",
                            "all-mini+",
                            "mini-only"),
                    List.of("SRS+", "SRS"),
                    List.of("zero", "limited", "consistent", "full"),
                    List.of("down", "rng"),
                    List.of("off", "tap", "hold"),
                    List.of("off", "tap", "hold"));

    /** Rules that can't be replayed if they differ. */
    private static final String[][] FIXED = {
        {"bagtype", "7-bag"},
        {"boardwidth", "10"},
        {"boardheight", "20"},
        {"boardbuffer", "20"},
        {"usebombs", "false"},
        {"garbageholesize", "1"},
        {"garbageentry", "instant"},
        {"garbageblocking", "combo blocking"},
        {"combotable", "multiplier"},
        {"garbagetargetbonus", "none"},
        {"garbageabsolutecap", "0"},
        {"receivemultiplier", "1"},
        {"cancelmultiplier", "1"},
        {"messiness_center", "false"},
        {"infinite_hold", "false"},
        {"infinite_movement", "false"},
        {"allow_harddrop", "true"},
        {"display_hold", "true"},
        {"inverted", "false"},
        {"are", "0"},
        {"lineclear_are", "0"},
        {"stock", "0"},
        {"can_undo", "false"},
        {"survivalmode", "none"},
        {"zenith", "false"},
        {"masterlevels", "false"},
        {"map", ""},
        {"allclear_charges", "false"},
        {"garbagequeue", "false"},
        {"garbagefavor", "0"},
        {"garbageattackcap", "0"},
        {"shielded", "0"}
    };

    static final String[] KEYS = {
        "moveLeft",
        "moveRight",
        "softDrop",
        "rotateCCW",
        "rotateCW",
        "rotate180",
        "hold",
        "hardDrop"
    };

    /** Kinds: key down, key up, attack sent, attack arrived, targets, target gone. */
    static final int KEY_DOWN = 0, KEY_UP = 1, ATTACK = 2, CONFIRM = 3, TARGET = 4, KNOCKOUT = 5;

    private static final int WIDTH = 6;

    final double[] numbers = DEFAULTS.clone();
    final int[] words = new int[WORDS.length];

    /** Until May 2025 holes followed another rule. */
    boolean old;

    /** Per event: frame, kind and four values. For keys number, tenth of a frame, hoisted. */
    private int[] e = new int[WIDTH * 256];

    int count, frames;

    TetrioRound() {
        for (int i = 0; i < words.length; i++) words[i] = ALLOWED.get(i).indexOf(WORD_DEFAULTS[i]);
    }

    /** The same round, but only the first frames. */
    TetrioRound until(int frame) {
        TetrioRound r = new TetrioRound();
        System.arraycopy(numbers, 0, r.numbers, 0, numbers.length);
        System.arraycopy(words, 0, r.words, 0, words.length);
        r.old = old;
        r.frames = Math.min(frame, frames);
        int n = 0;
        while (n < count && value(n, 0) < r.frames) n++;
        r.e = Arrays.copyOf(e, Math.max(1, n) * WIDTH);
        r.count = n;
        return r;
    }

    int value(int index, int column) {
        return e[index * WIDTH + column];
    }

    boolean is(int flagIndex) {
        return numbers[flagIndex] != 0;
    }

    boolean is(int what, String value) {
        return ALLOWED.get(what).get(words[what]).equals(value);
    }

    /** Wrong order or nonsense values are an error. */
    void add(int frame, int kind, int a, int b, int c, int d) {
        boolean valid =
                frame >= (count == 0 ? 0 : value(count - 1, 0))
                        && frame <= Tetrio.MAX_FRAMES
                        && count < InputLog.MAX_EVENTS
                        && kind >= KEY_DOWN
                        && kind <= KNOCKOUT
                        && (kind > KEY_UP || a >= 0 && a < KEYS.length && b >= 0 && b < 10)
                        && (kind != ATTACK || d >= 0 && d <= 1000);
        if (!valid) throw new IllegalArgumentException("event");
        if ((count + 1) * WIDTH > e.length) e = Arrays.copyOf(e, e.length * 2);
        int i = count++ * WIDTH;
        e[i] = frame;
        e[i + 1] = kind;
        e[i + 2] = a;
        e[i + 3] = b;
        e[i + 4] = c;
        e[i + 5] = d;
    }

    /** Returns false if the round can't be replayed with this rule. */
    boolean rule(String name, String value) {
        int i = Arrays.asList(NAMES).indexOf(name);
        if (i >= 0) {
            double v =
                    value.equals("true")
                            ? 1
                            : value.equals("false") ? 0 : Double.parseDouble(value);
            if (Double.isNaN(v) || Math.abs(v) > 1e12) throw new IllegalArgumentException("rule");
            numbers[i] = v;
            return true;
        }
        i = Arrays.asList(WORDS).indexOf(name);
        if (i >= 0) {
            int w = ALLOWED.get(i).indexOf(value);
            if (w >= 0) words[i] = w;
            return w >= 0;
        }
        for (String[] f : FIXED) if (f[0].equals(name)) return f[1].equals(value);
        return true;
    }

    void toJson(StringBuilder s) {
        s.append("{\"frames\": ")
                .append(frames)
                .append(", \"oldGarbage\": ")
                .append(old)
                .append(", \"options\": {");
        String k = "";
        for (int i = 0; i < NAMES.length; i++)
            if (i == SEED || numbers[i] != DEFAULTS[i]) {
                s.append(k)
                        .append('"')
                        .append(NAMES[i])
                        .append("\": ")
                        .append(
                                numbers[i] == (long) numbers[i]
                                        ? String.valueOf((long) numbers[i])
                                        : String.valueOf(numbers[i]));
                k = ", ";
            }
        for (int i = 0; i < WORDS.length; i++)
            s.append(", \"")
                    .append(WORDS[i])
                    .append("\": \"")
                    .append(ALLOWED.get(i).get(words[i]))
                    .append('"');
        s.append("},\n\"events\": [");
        for (int i = 0; i < count; i++) {
            s.append(i == 0 ? "[" : ",[");
            // Keys need only three more values.
            for (int j = 0; j < (value(i, 1) <= KEY_UP ? 5 : WIDTH); j++)
                s.append(j == 0 ? "" : ",").append(value(i, j));
            s.append(']');
        }
        s.append("]}");
    }

    static TetrioRound fromJson(Json j) {
        TetrioRound r = new TetrioRound();
        j.object(
                n -> {
                    switch (n) {
                        case "frames":
                            r.frames = j.integer();
                            break;
                        case "oldGarbage":
                            r.old = j.isTrue();
                            break;
                        case "options":
                            j.object(
                                    o -> {
                                        if (!r.rule(o, j.scalar()))
                                            throw new IllegalArgumentException("rule");
                                    });
                            break;
                        case "events":
                            j.list(
                                    () -> {
                                        int[] w = new int[WIDTH], z = {0};
                                        j.list(
                                                () -> {
                                                    if (z[0] >= WIDTH)
                                                        throw new IllegalArgumentException("event");
                                                    w[z[0]++] = j.integer();
                                                });
                                        r.add(w[0], w[1], w[2], w[3], w[4], w[5]);
                                    });
                            break;
                        default:
                            j.next();
                    }
                });
        if (r.frames < 0 || r.frames > Tetrio.MAX_FRAMES)
            throw new IllegalArgumentException("duration");
        return r;
    }
}
