package io.github.maxkax.tetrazen;

import android.content.Context;
import android.content.SharedPreferences;

import io.github.maxkax.tetrazen.core.Lesson;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

final class Lessons {
    private Lessons() {}

    private static String read(Context c, String file) {
        try (InputStream i = c.getAssets().open("training/" + file + ".txt")) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
            return o.toString("UTF-8");
        } catch (IOException e) {
            throw new IllegalStateException(file, e);
        }
    }

    static Lesson loadFrom(Context c, String id) {
        return Lesson.read(read(c, id));
    }

    static List<Lesson> all(Context c) {
        List<Lesson> l = new ArrayList<>();
        for (String id : read(c, "index").trim().split("\\s+")) l.add(loadFrom(c, id));
        return l;
    }

    static int group(String g) {
        return g.equals("basics")
                ? R.string.t_basics
                : g.equals("tspin") ? R.string.t_tspin : R.string.t_opener;
    }

    static String language(Context c) {
        return c.getResources().getConfiguration().getLocales().get(0).getLanguage();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("training", 0);
    }

    // The English course title is part of the key, so new courses in between don't shift anything.
    private static String key(Lesson l, int course, int stage) {
        return l.id + (l.mirrored ? "/mirrored/" : "/") + l.courses.get(course).name + "/" + stage;
    }

    static boolean isDone(Context c, Lesson l, int course, int stage) {
        return prefs(c).getBoolean(key(l, course, stage), false);
    }

    static void remember(Context c, Lesson l, int course, int stage) {
        prefs(c).edit().putBoolean(key(l, course, stage), true).apply();
    }

    static boolean mirrored(Context c, String id) {
        return prefs(c).getBoolean("mirrored/" + id, false);
    }

    static void choose(Context c, String id, boolean mirrored) {
        prefs(c).edit().putBoolean("mirrored/" + id, mirrored).apply();
    }

    /** Finished and total stages, mirrored ones count separately. */
    static int[] progress(Context c, Lesson l) {
        int finished = 0, all = 0;
        for (int k = 0; k < l.courses.size(); k++)
            for (int s = 1; s <= l.stageCount(); s++) {
                all++;
                if (isDone(c, l, k, s)) finished++;
            }
        return new int[] {finished, all};
    }
}
