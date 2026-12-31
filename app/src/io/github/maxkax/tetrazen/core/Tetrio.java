package io.github.maxkax.tetrazen.core;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Reads replays from TETR.IO (.ttr and .ttrm) and checks whether they can be recalculated exactly.
 */
public final class Tetrio {
    static final int MAX_FRAMES = InputLog.MAX_TIME / 1000 * 60;

    /** Today's rule for garbage holes applies from here on. */
    private static final long NEW_HOLES_SINCE =
            Instant.parse("2025-05-06T19:00:00Z").toEpochMilli();

    public enum Reason {
        QUICK_PLAY,
        RULES,
        DEVIATION
    }

    public static final class Unsupported extends IllegalArgumentException {
        public final Reason reason;

        Unsupported(Reason g) {
            super(g.name());
            reason = g;
        }
    }

    static final class Part {
        String name = "";
        TetrioRound round = new TetrioRound();

        /** Rules that have been read already. */
        private final Set<String> already = new HashSet<>();

        boolean works = true, active = true, won;
        int pieces = -1, rows = -1;
        long score = -1;
        double time = -1;

        /** Final board from bottom to top, or null. */
        String boardText;
    }

    public Mode mode;
    long date;

    /** Our score differs from the file, the board doesn't. */
    public boolean scoreDiffers;

    final List<Part[]> rounds = new ArrayList<>();
    public String[] names = {};

    /** Says nothing about whether it can be recalculated. */
    public static boolean isRecognized(String text) {
        String t = text.substring(0, Math.min(text.length(), 200000));
        return !t.contains("\"tetrazen-replay\"")
                && t.contains("\"replay\"")
                && (t.contains("\"events\"")
                        || t.contains("\"rounds\"")
                        || t.contains("\"leaderboard\""));
    }

    public static Tetrio read(String text) {
        if (text.length() > Replay.MAX_CHARS) throw new IllegalArgumentException("too large");
        try {
            return new Tetrio(text);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Replay", e);
        }
    }

    /**
     * Recalculates everything and turns it into our own replay. Throws Unsupported if a final board
     * differs from the file.
     */
    public Replay replay() {
        for (Part[] r : rounds) for (Part t : r) if (!t.works) throw new Unsupported(Reason.RULES);
        Replay a = new Replay();
        a.mode = mode;
        a.date = date;
        if (mode == Mode.VS) a.names = new String[] {Replay.name(names[0]), Replay.name(names[1])};
        for (Part[] r : rounds) {
            InputLog[] s = new InputLog[r.length];
            Game[] z = new Game[r.length];
            for (int i = 0; i < r.length; i++) {
                s[i] = log(r[i]);
                LogPlayer p = new LogPlayer(s[i]);
                p.runTo(s[i].preludeUntil);
                z[i] = p.game();
                if (z[i].placed() != r[i].pieces
                        || z[i].lineCount() != r[i].rows
                        || r[i].boardText != null && !r[i].boardText.equals(boardText(z[i].board)))
                    throw new Unsupported(Reason.DEVIATION);
                if (z[i].score() != r[i].score) scoreDiffers = true;
            }
            a.add(z, s);
            if (mode != Mode.VS) {
                a.end = z[0].end();
                a.time = z[0].time();
                a.rows = z[0].lineCount();
                a.score = z[0].score();
                continue;
            }
            for (int i = 0; i < 2; i++) if (r[i].won) a.wins[i]++;
            a.time += Math.max(z[0].time(), z[1].time());
            a.rows += z[0].lineCount();
            a.score += z[0].attack().generated();
            a.end = a.wins[0] > a.wins[1] ? Game.GOAL : Game.FULL;
        }
        return a;
    }

    private InputLog log(Part t) {
        t.round.frames = TetrioGame.frames(t.round, t.pieces);
        InputLog s =
                new InputLog(
                        mode,
                        (long) t.round.numbers[TetrioRound.SEED],
                        new Options().values(),
                        Replay.RULES);
        s.prelude = t.round;
        // In 40 Lines the file has the time more precisely than in whole frames.
        int full = (int) ((t.round.frames * 50L + 2) / 3), precise = (int) Math.round(t.time);
        s.preludeUntil =
                mode == Mode.LINES40 && Math.abs(precise - full) < 1000
                        ? precise
                        : mode == Mode.BLITZ ? Math.min(full, mode.timeLimitMs) : full;
        s.preludeEnd =
                mode == Mode.VS
                        ? t.won ? Game.RUNNING : Game.FULL
                        : mode == Mode.LINES40
                                ? t.rows >= mode.goalLines ? Game.GOAL : Game.FULL
                                : full >= mode.timeLimitMs - 100 ? Game.GOAL : Game.FULL;
        if (mode == Mode.BLITZ && s.preludeEnd == Game.GOAL) s.preludeUntil = mode.timeLimitMs;
        return s;
    }

    private Tetrio(String text) {
        Json j = new Json(text, 0);
        String[] header = {"", null};
        List<String> player = new ArrayList<>();
        int[] position = {-1};
        j.object(
                n -> {
                    switch (n) {
                        case "gamemode":
                            header[0] = j.scalar();
                            break;
                        case "ts":
                            header[1] = j.scalar();
                            break;
                        case "users":
                            j.list(
                                    () -> {
                                        String[] u = {""};
                                        j.object(
                                                k -> {
                                                    if (k.equals("username")) u[0] = j.scalar();
                                                    else j.next();
                                                });
                                        player.add(u[0]);
                                    });
                            break;
                        // Read later, the date has to be known first.
                        case "replay":
                            position[0] = j.position;
                            j.next();
                            break;
                        default:
                            j.next();
                    }
                });
        j.endOfText();
        if (position[0] < 0) throw new IllegalArgumentException("replay missing");
        if (header[0].startsWith("zenith")) throw new Unsupported(Reason.QUICK_PLAY);
        try {
            date = Instant.parse(header[1]).toEpochMilli();
        } catch (RuntimeException e) {
            date = System.currentTimeMillis();
        }
        Part only = new Part();
        only.name = player.isEmpty() ? "" : player.get(0);
        boolean[] league = {false};
        Json r = j.at(position[0]);
        r.object(
                n -> {
                    if (n.equals("rounds")) {
                        league[0] = true;
                        r.list(
                                () -> {
                                    List<Part> l = new ArrayList<>();
                                    r.list(
                                            () -> {
                                                Part t = new Part();
                                                r.object(k -> playerPart(r, k, t));
                                                if (t.active) l.add(t);
                                            });
                                    // Rounds one player didn't show up for
                                    if (l.size() < 2) return;
                                    if (l.size() > 2 || rounds.size() >= Replay.MAX_ROUNDS)
                                        throw new Unsupported(Reason.RULES);
                                    rounds.add(l.toArray(new Part[0]));
                                });
                    } else round(r, n, only);
                });
        if (league[0]) {
            if (rounds.isEmpty()) throw new IllegalArgumentException("rounds");
            mode = Mode.VS;
            names = new String[] {rounds.get(0)[0].name, rounds.get(0)[1].name};
            // Same order in every round
            for (Part[] t : rounds)
                if (!t[0].name.equals(names[0])) {
                    Part x = t[0];
                    t[0] = t[1];
                    t[1] = x;
                }
            for (Part[] t : rounds)
                if (!t[0].name.equals(names[0]) || !t[1].name.equals(names[1]))
                    throw new Unsupported(Reason.RULES);
        } else {
            mode =
                    header[0].equals("40l")
                            ? Mode.LINES40
                            : header[0].equals("blitz") ? Mode.BLITZ : null;
            if (mode == null) throw new Unsupported(Reason.RULES);
            rounds.add(new Part[] {only});
        }
        for (Part[] t : rounds)
            for (Part f : t) {
                f.round.old = date < NEW_HOLES_SINCE;
                // Inputs in the last frame still belong to the round.
                if (f.round.count > 0)
                    f.round.frames =
                            Math.max(f.round.frames, f.round.value(f.round.count - 1, 0) + 1);
                if (f.round.frames <= 0) throw new IllegalArgumentException("duration");
            }
    }

    private void playerPart(Json r, String k, Part t) {
        switch (k) {
            case "username":
                t.name = r.scalar();
                break;
            case "active":
                t.active = r.scalar().equals("true");
                break;
            case "alive":
                t.won = r.scalar().equals("true");
                break;
            case "replay":
                if (r.kind() == '{') r.object(n -> round(r, n, t));
                else r.next();
                break;
            default:
                r.next();
        }
    }

    /** The rules in the header win over the complete list at the end. */
    private static void rules(Json r, Part t, Set<String> already) {
        r.object(
                n -> {
                    if (n.equals("handling") && r.kind() == '{') {
                        rules(r, t, already);
                        return;
                    }
                    if (r.kind() == '{' || r.kind() == '[') {
                        r.next();
                        return;
                    }
                    String w = r.scalar();
                    if (!w.equals("null") && already.add(n) && !t.round.rule(n, w)) t.works = false;
                });
    }

    private static void round(Json r, String n, Part t) {
        switch (n) {
            case "frames":
                t.round.frames = Math.min(MAX_FRAMES, r.integer());
                break;
            case "options":
                t.already.clear();
                rules(r, t, t.already);
                break;
            case "events":
                r.list(() -> event(r, t));
                break;
            case "results":
                forObject(
                        r,
                        k -> {
                            if (k.equals("stats")) forObject(r, name -> result(r, name, t));
                            else r.next();
                        });
                break;
            default:
                r.next();
        }
    }

    /** Skips anything that isn't an object. */
    private static void forObject(Json j, Consumer<String> field) {
        if (j.kind() == '{') j.object(field);
        else j.next();
    }

    private static void result(Json r, String name, Part t) {
        switch (name) {
            case "piecesplaced":
                t.pieces = r.integer();
                break;
            case "lines":
                t.rows = r.integer();
                break;
            case "score":
                t.score = (long) Double.parseDouble(r.scalar());
                break;
            case "finaltime":
                t.time = Double.parseDouble(r.scalar());
                break;
            default:
                r.next();
        }
    }

    private static void event(Json r, Part t) {
        int[] frame = {-1}, data = {-1};
        String[] type = {""};
        r.object(
                n -> {
                    switch (n) {
                        case "frame":
                            frame[0] = r.integer();
                            break;
                        case "type":
                            type[0] = r.scalar();
                            break;
                        case "data":
                            data[0] = r.position;
                            r.next();
                            break;
                        default:
                            r.next();
                    }
                });
        if (data[0] < 0) return;
        Json d = r.at(data[0]);
        if (d.kind() != '{') return;
        switch (type[0]) {
            case "keydown":
            case "keyup":
                key(d, t, frame[0], type[0].equals("keydown"));
                break;
            case "ige":
                gameEvent(d, t, frame[0]);
                break;
            case "end":
                end(d, t);
                break;
        }
    }

    private static void key(Json d, Part t, int frame, boolean down) {
        String[] key = {""};
        double[] subframe = {0};
        boolean[] hoisted = {false};
        d.object(
                n -> {
                    switch (n) {
                        case "key":
                            key[0] = d.scalar();
                            break;
                        case "subframe":
                            subframe[0] = Double.parseDouble(d.scalar());
                            break;
                        case "hoisted":
                            hoisted[0] = d.scalar().equals("true");
                            break;
                        default:
                            d.next();
                    }
                });
        if (List.of("retry", "undo", "redo").contains(key[0])) t.works = false;
        int k = Arrays.asList(TetrioRound.KEYS).indexOf(key[0]);
        if (k < 0) return;
        int kind = down ? TetrioRound.KEY_DOWN : TetrioRound.KEY_UP;
        t.round.add(frame, kind, k, (int) Math.round(subframe[0] * 10), hoisted[0] ? 1 : 0, 0);
    }

    private static void end(Json d, Part t) {
        d.object(
                n -> {
                    if (n.equals("options") && d.kind() == '{') {
                        // These grow during the game, so the list at the end no longer has the
                        // starting value.
                        t.already.addAll(List.of("g", "garbagemultiplier", "garbagecap"));
                        rules(d, t, t.already);
                    } else if (n.equals("game"))
                        forObject(
                                d,
                                k -> {
                                    if (k.equals("board") && d.kind() == '[')
                                        t.boardText = boardText(d);
                                    else d.next();
                                });
                    else d.next();
                });
    }

    /** Garbage, targets and knockouts. */
    private static void gameEvent(Json d, Part t, int frame) {
        String[] type = {""};
        int[] data = {-1};
        d.object(
                n -> {
                    if (n.equals("type")) type[0] = d.scalar();
                    else {
                        if (n.equals("data")) data[0] = d.position;
                        d.next();
                    }
                });
        if (data[0] < 0) return;
        Json i = d.at(data[0]);
        if (i.kind() != '{') return;
        if (type[0].startsWith("interaction")) garbage(i, t, frame, type[0]);
        else if (type[0].equals("target")) targets(i, t, frame);
        else if (type[0].equals("kev"))
            i.object(
                    n -> {
                        if (n.equals("victim")) forObject(i, k -> victim(i, k, t, frame));
                        else i.next();
                    });
    }

    private static void garbage(Json i, Part t, int frame, String type) {
        String[] what = {""};
        int[] w = new int[5];
        i.object(
                n -> {
                    int k = Arrays.asList("iid", "gameid", "ackiid", "amt", "size").indexOf(n);
                    if (n.equals("type")) what[0] = i.scalar();
                    else if (k >= 0 && i.kind() != '{' && i.kind() != '[')
                        w[k] = (int) Double.parseDouble(i.scalar().replace("null", "0"));
                    else i.next();
                });
        if (!what[0].equals("garbage")) return;
        if (type.equals("interaction"))
            t.round.add(frame, TetrioRound.ATTACK, w[0], w[1], w[2], w[3]);
        else if (type.equals("interaction_confirm"))
            t.round.add(frame, TetrioRound.CONFIRM, w[0], w[1], 0, 0);
    }

    private static void targets(Json i, Part t, int frame) {
        List<Integer> z = new ArrayList<>();
        i.object(
                n -> {
                    if (n.equals("targets") && i.kind() == '[') i.list(() -> z.add(i.integer()));
                    else i.next();
                });
        if (z.isEmpty()) t.round.add(frame, TetrioRound.TARGET, 0, 0, 0, 0);
        for (int k = 0; k < z.size(); k++)
            t.round.add(frame, TetrioRound.TARGET, z.get(k), 0, k, z.size());
    }

    private static void victim(Json i, String name, Part t, int frame) {
        if (name.equals("gameid")) t.round.add(frame, TetrioRound.KNOCKOUT, i.integer(), 0, 0, 0);
        else i.next();
    }

    /** Board as text, one character per cell: dot, piece type or # for garbage. */
    private static String boardText(Json d) {
        StringBuilder s = new StringBuilder();
        // The file starts with the top row.
        d.list(
                () -> {
                    StringBuilder z = new StringBuilder();
                    d.list(
                            () -> {
                                String v = d.scalar();
                                if (v.equals("null")) z.append('.');
                                else if (v.equals("gb")) z.append('#');
                                else z.append(v.toUpperCase(Locale.ROOT).charAt(0));
                            });
                    s.insert(0, z);
                });
        return s.toString();
    }

    static String boardText(Board f) {
        StringBuilder s = new StringBuilder();
        for (int[] z : f.z)
            for (int v : z)
                s.append(v == 0 ? '.' : v == Board.PRESET ? '#' : Piece.NAMES.charAt(v - 1));
        return s.toString();
    }
}
