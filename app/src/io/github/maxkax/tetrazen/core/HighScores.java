package io.github.maxkax.tetrazen.core;

import java.util.ArrayList;
import java.util.List;

/**
 * The five best results of a mode. In 40 Lines the shortest time is first, otherwise the highest
 * score.
 */
public final class HighScores {
    public static final int COUNT = 5;
    private final boolean smallest;
    private final ArrayList<Long> values = new ArrayList<>();

    public HighScores(Mode m, String text) {
        smallest = m == Mode.LINES40;
        if (text != null)
            for (String s : text.split(";")) {
                try {
                    if (values.size() < COUNT) values.add(Long.parseLong(s));
                } catch (NumberFormatException e) { // skip
                }
            }
    }

    /** Returns the rank from 1, or 0 if it wasn't good enough. */
    public int insertScore(long value) {
        int i = 0;
        while (i < values.size() && (smallest ? values.get(i) <= value : values.get(i) >= value))
            i++;
        if (i >= COUNT) return 0;
        values.add(i, value);
        if (values.size() > COUNT) values.remove(COUNT);
        return i + 1;
    }

    public List<Long> list() {
        return values;
    }

    public String toText() {
        StringBuilder s = new StringBuilder();
        for (long w : values) s.append(s.length() == 0 ? "" : ";").append(w);
        return s.toString();
    }
}
