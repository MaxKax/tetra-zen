package io.github.maxkax.tetrazen.core;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class Replay {
    /** Goes up whenever the same inputs would lead to a different game. */
    public static final int RULES = 3;

    public static final String EXTENSION = ".json", MIME = "application/json";
    private static final String FORMAT = "tetrazen-replay", ROUNDS = ",\n\"rounds\":";

    /** File format version. Only files starting with a TETR.IO part need the newer one. */
    static final int VERSION = 2, WITH_PRELUDE = 3, MAX_ROUNDS = 50;

    public static final int MAX_CHARS = 24000000;

    /** The file is fine but belongs to another version of the app. */
    public static final class OtherVersion extends IllegalArgumentException {
        OtherVersion() {
            super("version");
        }
    }

    public Mode mode;
    public long date;

    /** Both players in VS, ours first. */
    public String[] names = {};

    public boolean continued;

    /** Result of the first board for the list. */
    public int end, rows, time;

    public long score;
    public int[] wins = {0, 0};
    int rules = RULES;
    public final List<InputLog[]> rounds = new ArrayList<>();

    public static Replay of(Game s, long date, boolean continued) {
        Replay a = new Replay();
        a.mode = s.mode;
        a.date = date;
        a.continued = continued;
        a.add(new Game[] {s}, new InputLog[] {s.log()});
        a.end = s.end();
        a.rows = s.lineCount();
        a.time = s.time();
        a.score = s.score();
        return a;
    }

    public void add(Game[] games, InputLog[] logs) {
        InputLog[] r = new InputLog[games.length];
        for (int i = 0; i < r.length; i++) {
            r[i] = logs[i].copy();
            r[i].ending(games[i]);
        }
        rules = r[0].rules;
        rounds.add(r);
    }

    /** Names for files and the network: short and without control characters. */
    public static String name(String s) {
        s = s.replaceAll("[\\p{Cntrl}|\\p{Cf}]", "").trim();
        return s.length() > 20 ? s.substring(0, 20) : s;
    }

    public boolean isFromTetrio() {
        for (InputLog[] r : rounds) for (InputLog s : r) if (s.prelude != null) return true;
        return false;
    }

    public String toText() {
        StringBuilder s =
                new StringBuilder(
                        "{\n\"format\": \""
                                + FORMAT
                                + "\",\n\"version\": "
                                + (isFromTetrio() ? WITH_PRELUDE : VERSION)
                                + ",\n\"rules\": "
                                + rules
                                + ",\n\"mode\": \""
                                + mode
                                + "\",\n\"date\": \""
                                + Instant.ofEpochMilli(date)
                                + "\",\n\"continued\": "
                                + continued
                                + ",\n\"players\": [");
        for (int i = 0; i < names.length; i++)
            s.append(i == 0 ? "" : ", ").append(Json.of(names[i]));
        s.append("],\n\"result\": {\"end\": ")
                .append(end)
                .append(", \"score\": ")
                .append(score)
                .append(", \"lines\": ")
                .append(rows)
                .append(", \"timeMs\": ")
                .append(time)
                .append(", \"wins\": [")
                .append(wins[0])
                .append(", ")
                .append(wins[1])
                .append("]}")
                .append(ROUNDS)
                .append(" [");
        for (int r = 0; r < rounds.size(); r++) {
            s.append(r == 0 ? "\n[" : ",\n[");
            for (int f = 0; f < rounds.get(r).length; f++) {
                s.append(f == 0 ? "\n" : ",\n");
                rounds.get(r)[f].toJson(s);
            }
            s.append("\n]");
        }
        return s.append("\n]\n}\n").toString();
    }

    /**
     * Reads only what the list needs. The text may be cut off inside the rounds if it comes from
     * toText.
     */
    public static Replay readHeader(String text) {
        int i = text.indexOf(ROUNDS);
        return readJson(i < 0 ? text : text.substring(0, i) + "}", false);
    }

    /** Throws IllegalArgumentException if the text is not a complete replay. */
    public static Replay read(String text) {
        if (text.length() > MAX_CHARS) throw new IllegalArgumentException("too large");
        try {
            return readJson(text, true);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Replay", e);
        }
    }

    private static Replay readJson(String text, boolean withRounds) {
        Replay a = new Replay();
        Json j = new Json(text, 0);
        String[] t = new String[3];
        int[] number = {-1, -1, -1};
        List<String> names = new ArrayList<>();
        List<Integer> wins = new ArrayList<>();
        j.object(
                n -> {
                    switch (n) {
                        case "format":
                            t[0] = j.text();
                            break;
                        case "mode":
                            t[1] = j.text();
                            break;
                        case "date":
                            t[2] = j.text();
                            break;
                        case "version":
                            number[0] = j.integer();
                            break;
                        case "rules":
                            number[1] = j.integer();
                            break;
                        case "continued":
                            a.continued = j.isTrue();
                            break;
                        case "players":
                            j.list(
                                    () -> {
                                        if (names.size() < 2) names.add(name(j.text()));
                                        else throw new IllegalArgumentException("names");
                                    });
                            break;
                        case "result":
                            j.object(
                                    e -> {
                                        switch (e) {
                                            case "end":
                                                a.end = j.integer();
                                                break;
                                            case "score":
                                                a.score = j.number();
                                                break;
                                            case "lines":
                                                a.rows = j.integer();
                                                break;
                                            case "timeMs":
                                                a.time = j.integer();
                                                break;
                                            case "wins":
                                                j.list(
                                                        () -> {
                                                            if (wins.size() < 2)
                                                                wins.add(j.integer());
                                                            else
                                                                throw new IllegalArgumentException(
                                                                        "wins");
                                                        });
                                                break;
                                            default:
                                                j.next();
                                        }
                                    });
                            break;
                        // Read later, the mode has to be known first.
                        case "rounds":
                            number[2] = j.position;
                            j.next();
                            break;
                        default:
                            j.next();
                    }
                });
        j.endOfText();
        if (!FORMAT.equals(t[0])) throw new IllegalArgumentException("format");
        if (number[0] < VERSION || number[0] > WITH_PRELUDE || number[1] < 1 || number[1] > RULES)
            throw new OtherVersion();
        a.rules = number[1];
        if (t[1] == null || t[2] == null) throw new IllegalArgumentException("header");
        a.mode = Mode.valueOf(t[1]);
        if (!a.mode.isRecorded()) throw new IllegalArgumentException("mode");
        a.date = Instant.parse(t[2]).toEpochMilli();
        int cells = a.mode == Mode.VS ? 2 : 1;
        if (cells == 2 && names.size() != 2) throw new IllegalArgumentException("names");
        if (cells == 2) a.names = names.toArray(new String[0]);
        for (int i = 0; i < wins.size(); i++) a.wins[i] = wins.get(i);
        if (!withRounds) return a;
        if (number[2] < 0) throw new IllegalArgumentException("rounds");
        Json r = j.at(number[2]);
        r.list(
                () -> {
                    List<InputLog> l = new ArrayList<>();
                    r.list(
                            () -> {
                                if (l.size() < cells) l.add(InputLog.fromJson(a.mode, r, a.rules));
                                else throw new IllegalArgumentException("boards");
                            });
                    if (l.size() != cells || a.rounds.size() >= MAX_ROUNDS)
                        throw new IllegalArgumentException("rounds");
                    a.rounds.add(l.toArray(new InputLog[0]));
                });
        if (a.rounds.isEmpty()) throw new IllegalArgumentException("rounds");
        return a;
    }

    /** Recalculates everything and compares it with the header. */
    public void check() {
        try {
            verify();
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Replay", e);
        }
    }

    private void verify() {
        for (InputLog[] r : rounds) {
            ReplayPlayer w = new ReplayPlayer(r);
            if (mode == Mode.VS) continue;
            w.go(w.duration);
            Game s = w.game(0);
            if (s.score() != score || s.lineCount() != rows || s.time() != time || s.end() != end)
                throw new IllegalArgumentException("result doesn't match");
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Replay && toText().equals(((Replay) o).toText());
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(new long[] {date, score, time});
    }
}
