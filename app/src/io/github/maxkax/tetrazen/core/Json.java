package io.github.maxkax.tetrazen.core;

import java.util.function.Consumer;

/**
 * Small JSON reader that hands out values one after another and keeps nothing else. Errors are
 * IllegalArgumentExceptions.
 */
final class Json {
    private static final int DEPTH = 32;
    private final String s;

    /** Reading continues here. Used to come back to a skipped value later. */
    int position;

    private int depth;

    Json(String s, int position) {
        this.s = s;
        this.position = position;
    }

    private static IllegalArgumentException error(String what) {
        return new IllegalArgumentException("JSON: " + what);
    }

    private char front() {
        while (position < s.length() && " \t\r\n\uFEFF".indexOf(s.charAt(position)) >= 0)
            position++;
        if (position >= s.length()) throw error("unexpected end");
        return s.charAt(position);
    }

    private void take(char c) {
        if (front() != c) throw error("expected " + c);
        position++;
    }

    private boolean accept(char c) {
        if (front() != c) return false;
        position++;
        return true;
    }

    /** Called once per name. The caller has to read or skip the value. */
    void object(Consumer<String> name) {
        take('{');
        if (++depth > DEPTH) throw error("nested too deeply");
        if (!accept('}')) {
            do {
                String n = text();
                take(':');
                name.accept(n);
            } while (accept(','));
            take('}');
        }
        depth--;
    }

    void list(Runnable item) {
        take('[');
        if (++depth > DEPTH) throw error("nested too deeply");
        if (!accept(']')) {
            do item.run();
            while (accept(','));
            take(']');
        }
        depth--;
    }

    /** Array with a known layout: begin, value, separator, value, end. */
    void begin() {
        take('[');
    }

    void separator() {
        take(',');
    }

    void end() {
        take(']');
    }

    /** Separate reader starting at an earlier position. */
    Json at(int position) {
        return new Json(s, position);
    }

    String text() {
        take('"');
        StringBuilder b = new StringBuilder();
        while (true) {
            if (position >= s.length()) throw error("text");
            char c = s.charAt(position++);
            if (c == '"') return b.toString();
            if (c < ' ') throw error("control character");
            if (c != '\\') {
                b.append(c);
                continue;
            }
            if (position >= s.length()) throw error("text");
            c = s.charAt(position++);
            int i = "\"\\/bfnrt".indexOf(c);
            if (i >= 0) b.append("\"\\/\b\f\n\r\t".charAt(i));
            else if (c == 'u'
                    && position + 4 <= s.length()
                    && s.substring(position, position + 4).matches("[0-9a-fA-F]{4}")) {
                b.append((char) Integer.parseInt(s.substring(position, position + 4), 16));
                position += 4;
            } else throw error("invalid escape");
        }
    }

    long number() {
        front();
        int a = position;
        if (s.charAt(position) == '-') position++;
        while (position < s.length() && s.charAt(position) >= '0' && s.charAt(position) <= '9')
            position++;
        if (position < s.length() && ".eE".indexOf(s.charAt(position)) >= 0)
            throw error("not an integer");
        try {
            return Long.parseLong(s.substring(a, position));
        } catch (NumberFormatException e) {
            throw error("number");
        }
    }

    int integer() {
        long v = number();
        if (v != (int) v) throw error("number too large");
        return (int) v;
    }

    boolean isTrue() {
        front();
        for (String w : new String[] {"true", "false"})
            if (s.startsWith(w, position)) {
                position += w.length();
                return w.equals("true");
            }
        throw error("true or false");
    }

    /** Number, boolean, string or null as text. */
    String scalar() {
        if (front() == '"') return text();
        if (front() == '{' || front() == '[') throw error("scalar value");
        int a = position;
        next();
        return s.substring(a, position);
    }

    /** What comes next, for example '{', or 'n' for null. */
    char kind() {
        return front();
    }

    void next() {
        char c = front();
        if (c == '{') object(n -> next());
        else if (c == '[') list(this::next);
        else if (c == '"') text();
        else {
            int a = position;
            while (position < s.length()
                    && "+-.0123456789abcdefghijklmnopqrstuvwxyzE".indexOf(s.charAt(position)) >= 0)
                position++;
            if (!s.substring(a, position)
                    .matches("true|false|null|-?\\d{1,30}(\\.\\d{1,30})?([eE][+-]?\\d{1,5})?"))
                throw error("value");
        }
    }

    /** Only whitespace may follow the last value. */
    void endOfText() {
        if (!s.substring(position).trim().isEmpty()) throw error("trailing text");
    }

    static String of(String t) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : t.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < ' ' || Character.isSurrogate(c))
                b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }
}
