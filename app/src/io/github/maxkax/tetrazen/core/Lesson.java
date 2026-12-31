package io.github.maxkax.tetrazen.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A lesson from one of the text files in assets/training. */
public final class Lesson {
    /** English is the fallback. */
    public static final class Text {
        public final Map<String, String> byLanguage = new HashMap<>();

        /** Version for the mirrored exercise, empty if the text fits both. */
        public final Map<String, String> mirrored = new HashMap<>();

        public String in(String language) {
            return byLanguage.getOrDefault(language, byLanguage.getOrDefault("en", ""));
        }

        private void mirror(Text t) {
            byLanguage.putAll(t.mirrored.isEmpty() ? t.byLanguage : t.mirrored);
        }
    }

    /** Part of the introduction, either text or an image (rows from top to bottom). */
    public static final class Section {
        public Text text;
        public String[] image;
    }

    public static final class Phase {
        public final Text text = new Text();

        /**
         * Rows from top to bottom: '.' empty, '#' already there, letters for the pieces of this
         * phase.
         */
        public String[] start, target;

        /** Piece sequence of the first stage and, if given, of the second one. */
        public final List<String> sequences = new ArrayList<>();

        /** Required clear as named by Scoring, for example "T-SPIN DOUBLE", or empty. */
        public String clear = "";

        public String sequence(int stage) {
            return sequences.get(Math.min(stage, sequences.size()) - 1);
        }

        /** Board after this phase, full rows removed and everything gray. */
        public String[] after() {
            List<String> l = new ArrayList<>();
            for (String r : target) if (r.indexOf('.') >= 0) l.add(r.replaceAll("[A-Z]", "#"));
            return l.toArray(new String[0]);
        }

        /** Type of the piece that clears the rows, or -1 if no row gets full in this phase. */
        public int clearer(int stage) {
            StringBuilder full = new StringBuilder();
            for (String r : target) if (r.indexOf('.') < 0) full.append(r);
            char fixed = clear.contains("T-SPIN") ? 'T' : clear.equals("QUAD") ? 'I' : 0;
            if (fixed != 0) return Piece.NAMES.indexOf(fixed);
            String f = sequence(stage);
            for (int i = f.length() - 1; i >= 0; i--)
                if (full.indexOf(f.substring(i, i + 1)) >= 0)
                    return Piece.NAMES.indexOf(f.charAt(i));
            return -1;
        }

        /** Target cells of the type as x, y or null. */
        public int[] placements(int type) {
            int[] c = new int[8];
            int n = 0;
            for (int i = 0; i < target.length; i++)
                for (int x = 0; x < Board.WIDTH; x++)
                    if (target[i].charAt(x) == Piece.NAMES.charAt(type)) {
                        if (n == 8) return null;
                        c[n++] = x;
                        c[n++] = target.length - 1 - i;
                    }
            return n == 8 ? c : null;
        }
    }

    public static final class Course {
        public final Text title = new Text();

        /** English title from the file, the same for the mirrored lesson. */
        public String name = "";

        public final List<Phase> phases = new ArrayList<>();
    }

    public String id = "", group = "";
    public final List<String> sources = new ArrayList<>();
    public final Text title = new Text();
    public final List<Section> introduction = new ArrayList<>();
    public final List<Course> courses = new ArrayList<>();

    public boolean mirrored;

    public boolean canMirror() {
        return group.equals("opener");
    }

    /**
     * The same exercises with sides swapped. L becomes J and S becomes Z, also in the sequences.
     */
    public Lesson mirror() {
        Lesson l = new Lesson();
        l.id = id;
        l.group = group;
        l.mirrored = !mirrored;
        l.sources.addAll(sources);
        l.title.byLanguage.putAll(title.byLanguage);
        for (Section a : introduction)
            if (a.image != null) {
                Section b = new Section();
                b.image = mirror(a.image);
                l.introduction.add(b);
            }
        for (Course k : courses) {
            Course n = new Course();
            n.title.mirror(k.title);
            n.name = k.name;
            for (Phase p : k.phases) {
                Phase q = new Phase();
                q.text.mirror(p.text);
                q.start = mirror(p.start);
                q.target = mirror(p.target);
                for (String f : p.sequences) q.sequences.add(swapLetters(f));
                q.clear = p.clear;
                n.phases.add(q);
            }
            l.courses.add(n);
        }
        return l;
    }

    private static String[] mirror(String[] rows) {
        String[] r = new String[rows.length];
        for (int i = 0; i < r.length; i++)
            r[i] = swapLetters(new StringBuilder(rows[i]).reverse().toString());
        return r;
    }

    private static String swapLetters(String s) {
        StringBuilder t = new StringBuilder();
        for (char c : s.toCharArray())
            t.append(c == 'L' ? 'J' : c == 'J' ? 'L' : c == 'S' ? 'Z' : c == 'Z' ? 'S' : c);
        return t.toString();
    }

    /** Site name of a link, for example "four.lol". */
    public static String page(String link) {
        return link.replaceFirst("^https://(www\\.)?", "").replaceFirst("/.*", "");
    }

    /** Only openers are built from memory. For movement and T-spins the shape is already there. */
    public int stageCount() {
        return group.equals("opener") ? Training.STAGES : 1;
    }

    /** What follows stage s of course k as {k, s}, or null at the end of the lesson. */
    public int[] nextStage(int k, int s) {
        if (s < stageCount()) return new int[] {k, s + 1};
        return k + 1 < courses.size() ? new int[] {k + 1, 1} : null;
    }

    /** Throws IllegalArgumentException with the line number if something is wrong. */
    public static Lesson read(String content) {
        Lesson l = new Lesson();
        Course k = null;
        Phase p = null;
        String[] lines = content.split("\r?\n");
        int i = 0;
        try {
            for (; i < lines.length; i++) {
                String z = lines[i].trim();
                if (z.isEmpty() || z.startsWith("//")) continue;
                if (z.equals("course")) {
                    l.courses.add(k = new Course());
                    p = null;
                    continue;
                }
                if (z.equals("phase")) {
                    k.phases.add(p = new Phase());
                    continue;
                }
                if (z.equals("picture") || z.equals("start") || z.equals("target")) {
                    List<String> r = new ArrayList<>();
                    while (!lines[++i].trim().equals("end")) r.add(row(lines[i].trim()));
                    String[] b = r.toArray(new String[0]);
                    if (z.equals("picture")) {
                        Section a = new Section();
                        a.image = b;
                        l.introduction.add(a);
                    } else if (z.equals("start")) p.start = b;
                    else p.target = b;
                    continue;
                }
                int d = z.indexOf(':');
                String name = z.substring(0, d), value = z.substring(d + 1).trim(), language = "en";
                int dot = name.indexOf('.');
                if (dot > 0) {
                    language = name.substring(dot + 1);
                    name = name.substring(0, dot);
                }
                switch (name) {
                    case "id":
                        l.id = value;
                        break;
                    case "group":
                        l.group = value;
                        break;
                    case "source":
                        if (!value.startsWith("https://"))
                            throw new IllegalArgumentException("source");
                        l.sources.add(value);
                        break;
                    case "title":
                        (k == null ? l.title : k.title).byLanguage.put(language, value);
                        break;
                    case "mirrored":
                        (p == null ? k.title : p.text).mirrored.put(language, value);
                        break;
                    case "text":
                        if (p != null) {
                            p.text.byLanguage.put(language, value);
                            break;
                        }
                        // Start a new paragraph once the last one has this language already.
                        Section a =
                                l.introduction.isEmpty()
                                        ? null
                                        : l.introduction.get(l.introduction.size() - 1);
                        if (a == null
                                || a.text == null
                                || a.text.byLanguage.containsKey(language)) {
                            l.introduction.add(a = new Section());
                            a.text = new Text();
                        }
                        a.text.byLanguage.put(language, value);
                        break;
                    case "queue":
                        p.sequences.add(value);
                        break;
                    case "clear":
                        p.clear = value;
                        break;
                    default:
                        throw new IllegalArgumentException("unknown: " + name);
                }
            }
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(
                    l.id + ", line " + (i + 1) + ": " + e.getMessage(), e);
        }
        l.check();
        return l;
    }

    private static String row(String r) {
        if (!r.matches("[.#IJLOSTZ]{10}")) throw new IllegalArgumentException("row " + r);
        return r;
    }

    private void check() {
        if (id.isEmpty() || group.isEmpty() || courses.isEmpty())
            throw new IllegalArgumentException(id + ": id, group or course missing");
        for (Course k : courses) {
            k.name = k.title.in("en");
            String[] previous = {};
            for (Phase p : k.phases) {
                String where =
                        id
                                + ", "
                                + k.title.in("en")
                                + ", phase "
                                + (k.phases.indexOf(p) + 1)
                                + ": ";
                if (p.start == null) p.start = previous;
                if (p.target == null
                        || p.sequences.isEmpty()
                        || p.sequences.size() > Training.STAGES)
                    throw new IllegalArgumentException(where + "target or queue missing");
                // The target has to build on the start.
                String[] old =
                        Arrays.stream(p.target)
                                .map(r -> r.replaceAll("[A-Z]", "."))
                                .toArray(String[]::new);
                if (!Arrays.equals(withoutBlank(old), withoutBlank(p.start)))
                    throw new IllegalArgumentException(where + "target doesn't fit the start");
                for (String f : p.sequences)
                    for (int t = 0; t < 7; t++) {
                        String n = Piece.NAMES.substring(t, t + 1);
                        int number = f.length() - f.replace(n, "").length();
                        boolean present = String.join("", p.target).contains(n);
                        if (number > 1
                                || present != (number == 1)
                                || present && p.placements(t) == null)
                            throw new IllegalArgumentException(where + "piece " + n);
                    }
                previous = p.after();
            }
        }
    }

    private static String[] withoutBlank(String[] r) {
        int i = 0;
        while (i < r.length && r[i].equals("..........")) i++;
        return Arrays.copyOfRange(r, i, r.length);
    }
}
