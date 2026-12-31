package io.github.maxkax.tetrazen;

import android.content.Context;
import android.content.SharedPreferences;

import io.github.maxkax.tetrazen.core.Game;
import io.github.maxkax.tetrazen.core.HighScores;
import io.github.maxkax.tetrazen.core.Mode;
import io.github.maxkax.tetrazen.core.ZenLevel;

import java.text.NumberFormat;
import java.util.Locale;

final class RoundStore {
    private RoundStore() {}

    static final Mode[] MODES = {Mode.ZEN, Mode.LINES40, Mode.BLITZ, Mode.MARATHON};

    static int name(Mode m) {
        switch (m) {
            case LINES40:
                return R.string.mode_lines;
            case BLITZ:
                return R.string.mode_blitz;
            case MARATHON:
                return R.string.mode_marathon;
            case VS:
                return R.string.vs;
            default:
                return R.string.mode_zen;
        }
    }

    static int description(Mode m) {
        switch (m) {
            case LINES40:
                return R.string.about_lines;
            case BLITZ:
                return R.string.about_blitz;
            case MARATHON:
                return R.string.about_marathon;
            default:
                return R.string.about_zen;
        }
    }

    private static SharedPreferences rounds(Context c) {
        return c.getSharedPreferences("rounds", 0);
    }

    static String loadFrom(Context c, Mode m) {
        return rounds(c).getString(m.name(), null);
    }

    static void store(Context c, Mode m, String text) {
        SharedPreferences.Editor e = rounds(c).edit();
        if (text == null) e.remove(m.name());
        else e.putString(m.name(), text);
        e.apply();
    }

    /** Zen totals are stored apart from the saved round, so they never get lost. */
    static void storeZen(Context c, Game s) {
        rounds(c).edit().putLong("zenScore", s.score()).putInt("zenLines", s.lineCount()).apply();
        store(c, Mode.ZEN, s.toText());
    }

    static long[] zen(Context c) {
        return new long[] {rounds(c).getLong("zenScore", 0), rounds(c).getInt("zenLines", 0)};
    }

    static String zenLevel(Context c, long score) {
        return c.getString(R.string.zen_level, number(c, ZenLevel.level(score)));
    }

    static HighScores bestValues(Context c, Mode m) {
        return new HighScores(
                m, c.getSharedPreferences("high_scores", 0).getString(m.name(), null));
    }

    static void store(Context c, Mode m, HighScores b) {
        c.getSharedPreferences("high_scores", 0).edit().putString(m.name(), b.toText()).apply();
    }

    static String time(long ms, boolean precise) {
        long s = ms / 1000;
        return precise
                ? String.format(Locale.ROOT, "%d:%02d.%03d", s / 60, s % 60, ms % 1000)
                : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    static String value(Context c, Mode m, long w) {
        return m == Mode.LINES40 ? time(w, true) : number(c, w);
    }

    static String number(Context c, long w) {
        return NumberFormat.getInstance(c.getResources().getConfiguration().getLocales().get(0))
                .format(w);
    }
}
