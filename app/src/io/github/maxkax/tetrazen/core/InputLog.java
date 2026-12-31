package io.github.maxkax.tetrazen.core;

import java.util.Arrays;
import java.util.List;

/**
 * Timed inputs of a round. With the seed and the options the same round plays out the same
 * everywhere. Codes: LRXZUCD actions, s soft drop, r direction, o option, g incoming rows, w
 * continue endlessly.
 */
public final class InputLog {
    static final String ACTIONS = "LRXZUCD";

    /** Names of the actions in the replay, same order as ACTIONS. */
    private static final List<String> NAMES =
            List.of("left", "right", "rotateCw", "rotateCcw", "rotate180", "hold", "hardDrop");

    static final int OPTION = 1000000;

    /** Longest round and most inputs, so a foreign file can't block anything. */
    public static final int MAX_TIME = 6 * 3600 * 1000, MAX_EVENTS = 400000;

    public final Mode mode;
    public final long seed;
    final int[] start;

    /** Rules version, see Replay.RULES. */
    final int rules;

    /**
     * Beginning from a TETR.IO replay or null. It lasts until preludeUntil, then the inputs apply.
     */
    TetrioRound prelude;

    int preludeUntil;

    /** How a round that comes entirely from TETR.IO ends. */
    int preludeEnd;

    private int[] last;
    int[] time = new int[64], value = new int[64];
    char[] kind = new char[64];
    int count;

    /** Game time and checksum at the end, -1 while the round is running. */
    public int endTime = -1;

    long checksum;

    InputLog(Mode mode, long seed, int[] start, int rules) {
        this.rules = rules;
        this.mode = mode;
        this.seed = seed;
        this.start = start;
        last = start.clone();
    }

    public int size() {
        return count;
    }

    public Game newGame() {
        return new Game(mode, Options.from(start), seed, rules);
    }

    void note(int z, char a, int w) {
        if (count == time.length) {
            time = Arrays.copyOf(time, count * 2);
            value = Arrays.copyOf(value, count * 2);
            kind = Arrays.copyOf(kind, count * 2);
        }
        time[count] = z;
        kind[count] = a;
        value[count++] = w;
    }

    void options(int z, Options o) {
        int[] now = o.values();
        for (int i = 0; i < now.length; i++)
            if (now[i] != last[i]) note(z, 'o', i * OPTION + now[i]);
        last = now;
    }

    void ending(Game s) {
        endTime = s.time();
        checksum = s.checksum();
    }

    InputLog until(int n) {
        InputLog s = new InputLog(mode, seed, start, rules);
        s.prelude = prelude;
        s.preludeUntil = preludeUntil;
        s.preludeEnd = preludeEnd;
        s.time = Arrays.copyOf(time, Math.max(64, n));
        s.value = Arrays.copyOf(value, Math.max(64, n));
        s.kind = Arrays.copyOf(kind, Math.max(64, n));
        s.count = n;
        for (int i = 0; i < n; i++)
            if (kind[i] == 'o') s.last[value[i] / OPTION] = value[i] % OPTION;
        return s;
    }

    /** For continuing at time t: the rest of the prelude is dropped. */
    void shorten(int t) {
        if (prelude == null || t >= preludeUntil) return;
        prelude = prelude.until(frames(t));
        preludeUntil = t;
        preludeEnd = Game.RUNNING;
    }

    /** Number of TETR.IO frames calculated after t ms. */
    int frames(int t) {
        return t >= preludeUntil
                ? prelude.frames
                : Math.min(prelude.frames, (int) ((t * 3L + 49) / 50));
    }

    InputLog copy() {
        InputLog s = until(count);
        s.endTime = endTime;
        s.checksum = checksum;
        return s;
    }

    void play(Game s, int i) {
        int a = ACTIONS.indexOf(kind[i]), w = value[i];
        if (a >= 0) {
            s.action(a);
            return;
        }
        switch (kind[i]) {
            case 's':
                s.setSoftDrop(w == 1);
                break;
            case 'r':
                s.setDirection(w);
                break;
            case 'o':
                s.opt.set(w / OPTION, w % OPTION);
                s.optionsChanged();
                break;
            case 'g':
                s.receive(w);
                break;
            case 'w':
                s.continueEndless();
                break;
            default:
                throw new IllegalArgumentException("input");
        }
    }

    /** Inputs from number from on, each as the gap in ms, code and value. */
    public String inputs(int from) {
        StringBuilder s = new StringBuilder();
        for (int i = from; i < count; i++) {
            if (i > from) s.append(' ');
            s.append(time[i] - (i == 0 ? 0 : time[i - 1])).append(kind[i]);
            if (ACTIONS.indexOf(kind[i]) < 0 && kind[i] != 'w') s.append(value[i]);
        }
        return s.toString();
    }

    /** Throws a RuntimeException if something is wrong. */
    public void readInputs(String t) {
        if (t.isEmpty()) return;
        for (String e : t.split(" ")) {
            int p = 0;
            while (p < e.length() && Character.isDigit(e.charAt(p))) p++;
            if (p == 0 || p == e.length()) throw new IllegalArgumentException("input");
            int z = Integer.parseInt(e.substring(0, p)) + (count == 0 ? 0 : time[count - 1]);
            char a = e.charAt(p);
            boolean without = ACTIONS.indexOf(a) >= 0 || a == 'w';
            if (without != (p + 1 == e.length())) throw new IllegalArgumentException("input");
            foreign(z, a, without ? 0 : Integer.parseInt(e.substring(p + 1)));
        }
    }

    /** Checks and notes an input that doesn't come from our own game. */
    private void foreign(int z, char a, int w) {
        boolean valid =
                ACTIONS.indexOf(a) >= 0
                        || a == 'w'
                        || a == 's' && (w == 0 || w == 1)
                        || a == 'r' && w >= -1 && w <= 1
                        || a == 'g' && mode == Mode.VS && w > 0 && w <= Attack.MAX_AT_ONCE
                        || a == 'o' && w >= 0;
        if (!valid
                || count >= MAX_EVENTS
                || z > MAX_TIME
                || z < (count == 0 ? preludeUntil : time[count - 1]))
            throw new IllegalArgumentException("input");
        if (a == 'o') new Options().set(w / OPTION, w % OPTION);
        note(z, a, w);
        if (a == 'o') last[w / OPTION] = w % OPTION;
    }

    /** Inputs from the LAN: all lie between the last known and the new time. */
    public void append(String t, int fromTime, int until) {
        int n = count;
        readInputs(t);
        if (count > n && (time[n] < fromTime || time[count - 1] > until))
            throw new IllegalArgumentException("time");
    }

    public String optionsText() {
        StringBuilder s = new StringBuilder();
        for (int v : start) s.append(s.length() == 0 ? "" : ",").append(v);
        return s.toString();
    }

    public static InputLog create(Mode m, long seed, String options) {
        return create(m, seed, options, Replay.RULES);
    }

    private static InputLog create(Mode m, long seed, String options, int rules) {
        String[] t = options.split(",");
        int[] w = new int[t.length];
        for (int i = 0; i < w.length; i++) w[i] = Integer.parseInt(t[i]);
        Options.from(w);
        return new InputLog(m, seed, w, rules);
    }

    /** For unfinished rounds. Rounds taken over are not saved. */
    String toText() {
        if (prelude != null) throw new IllegalStateException("prelude");
        return Long.toHexString(seed)
                + "|"
                + optionsText()
                + "|"
                + inputs(0)
                + "|"
                + endTime
                + "|"
                + Long.toHexString(checksum)
                + "|"
                + rules;
    }

    static InputLog fromText(Mode m, String text) {
        String[] t = text.split("\\|", -1);
        if (t.length != 6) throw new IllegalArgumentException("input log");
        int r = Integer.parseInt(t[5]);
        if (r < 1 || r > Replay.RULES) throw new IllegalArgumentException("input log");
        InputLog s = create(m, Long.parseUnsignedLong(t[0], 16), t[1], r);
        s.readInputs(t[2]);
        s.endTime = Integer.parseInt(t[3]);
        s.checksum = Long.parseUnsignedLong(t[4], 16);
        s.checkEnd();
        return s;
    }

    private void checkEnd() {
        if (endTime < -1 || endTime > MAX_TIME) throw new IllegalArgumentException("input log");
    }

    void toJson(StringBuilder s) {
        s.append("{\"seed\": \"").append(Long.toHexString(seed)).append("\", \"options\": {");
        for (int i = 0; i < start.length; i++)
            s.append(i == 0 ? "\"" : ", \"")
                    .append(Options.NAMES[i])
                    .append("\": ")
                    .append(start[i]);
        s.append("},\n");
        if (prelude != null) {
            s.append("\"tetrio\": {\"untilMs\": ")
                    .append(preludeUntil)
                    .append(", \"end\": ")
                    .append(preludeEnd)
                    .append(", \"round\": ");
            prelude.toJson(s);
            s.append("},\n");
        }
        s.append("\"inputs\": [");
        for (int i = 0; i < count; i++) {
            int a = ACTIONS.indexOf(kind[i]), w = value[i];
            s.append(i == 0 ? "[" : ",[").append(time[i]).append(",\"");
            if (a >= 0) s.append(NAMES.get(a)).append('"');
            else
                switch (kind[i]) {
                    case 's':
                        s.append("softDrop\",").append(w);
                        break;
                    case 'r':
                        s.append("direction\",").append(w);
                        break;
                    case 'g':
                        s.append("garbage\",").append(w);
                        break;
                    case 'o':
                        s.append("option\",\"")
                                .append(Options.NAMES[w / OPTION])
                                .append("\",")
                                .append(w % OPTION);
                        break;
                    default:
                        s.append("endless\"");
                }
            s.append(']');
        }
        s.append("],\n\"endMs\": ")
                .append(endTime)
                .append(", \"checksum\": \"")
                .append(Long.toHexString(checksum))
                .append("\"}");
    }

    static InputLog fromJson(Mode m, Json j, int rules) {
        String[] t = new String[2];
        int[] opt = new int[Options.SIZE_ALL], end = {-2}, position = {-1}, preludeInfo = {-1, 0};
        TetrioRound[] round = {null};
        Arrays.fill(opt, -1);
        j.object(
                n -> {
                    switch (n) {
                        case "seed":
                            t[0] = j.text();
                            break;
                        case "checksum":
                            t[1] = j.text();
                            break;
                        case "endMs":
                            end[0] = j.integer();
                            break;
                        case "options":
                            j.object(
                                    o -> {
                                        int i = Arrays.asList(Options.NAMES).indexOf(o);
                                        if (i < 0) j.next();
                                        else opt[i] = j.integer();
                                    });
                            break;
                        case "tetrio":
                            j.object(
                                    o -> {
                                        switch (o) {
                                            case "untilMs":
                                                preludeInfo[0] = j.integer();
                                                break;
                                            case "end":
                                                preludeInfo[1] = j.integer();
                                                break;
                                            case "round":
                                                round[0] = TetrioRound.fromJson(j);
                                                break;
                                            default:
                                                j.next();
                                        }
                                    });
                            break;
                        // Read later, seed and options have to be there first.
                        case "inputs":
                            position[0] = j.position;
                            j.next();
                            break;
                        default:
                            j.next();
                    }
                });
        if (t[0] == null || t[1] == null || position[0] < 0)
            throw new IllegalArgumentException("input log");
        Options.from(opt);
        InputLog s = new InputLog(m, Long.parseUnsignedLong(t[0], 16), opt, rules);
        if (round[0] != null) {
            if (preludeInfo[0] < 0
                    || preludeInfo[0] > MAX_TIME
                    || preludeInfo[1] < Game.RUNNING
                    || preludeInfo[1] > Game.FULL
                    || m == Mode.MARATHON) throw new IllegalArgumentException("prelude");
            s.prelude = round[0];
            s.preludeUntil = preludeInfo[0];
            s.preludeEnd = preludeInfo[1];
        }
        Json e = j.at(position[0]);
        e.list(() -> s.input(e));
        s.checksum = Long.parseUnsignedLong(t[1], 16);
        s.endTime = end[0];
        s.checkEnd();
        return s;
    }

    /** [time, name] or [time, name, value], for options [time, "option", name, value]. */
    private void input(Json j) {
        j.begin();
        int z = j.integer(), w = 0;
        j.separator();
        String n = j.text();
        int a = NAMES.indexOf(n);
        char c =
                a >= 0
                        ? ACTIONS.charAt(a)
                        : n.equals("softDrop")
                                ? 's'
                                : n.equals("direction")
                                        ? 'r'
                                        : n.equals("garbage")
                                                ? 'g'
                                                : n.equals("option")
                                                        ? 'o'
                                                        : n.equals("endless") ? 'w' : '?';
        if (a < 0 && c != 'w') {
            j.separator();
            if (c == 'o') {
                w = Arrays.asList(Options.NAMES).indexOf(j.text()) * OPTION;
                j.separator();
                int v = j.integer();
                if (w < 0 || v < 0 || v >= OPTION) throw new IllegalArgumentException("option");
                w += v;
            } else w = j.integer();
        }
        j.end();
        foreign(z, c, w);
    }
}
