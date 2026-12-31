package io.github.maxkax.tetrazen.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Maps keys to actions for one device type. Codes as in KeyEvent. */
public final class KeyBindings {
    public static final int LEFT = 0,
            RIGHT = 1,
            SOFT = 2,
            HARD = 3,
            CCW = 4,
            CW = 5,
            ROTATE_180 = 6,
            HOLD = 7,
            PAUSE = 8,
            NEW = 9;
    public static final int ACTIONS = 10;

    private static final String KEYBOARD =
            "21:0,22:1,20:2,62:3,54:4,113:4,114:4,52:5,19:5,29:6,31:7,59:7,60:7,111:8,44:8,46:9";
    private static final String CONTROLLER =
            "21:0,22:1,20:2,19:3,96:4,99:4,97:5,100:6,102:7,103:7,108:8,109:9";

    private final Map<Integer, Integer> map = new TreeMap<>();
    private final boolean controller;

    /** text is null for the defaults. */
    public KeyBindings(boolean controller, String text) {
        this.controller = controller;
        if (text == null || !read(text)) defaults();
    }

    private boolean read(String text) {
        map.clear();
        if (text.isEmpty()) return true;
        try {
            for (String s : text.split(",")) {
                String[] t = s.split(":");
                int a = Integer.parseInt(t[1]);
                if (a < 0 || a >= ACTIONS) return false;
                map.put(Integer.parseInt(t[0]), a);
            }
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public void defaults() {
        read(controller ? CONTROLLER : KEYBOARD);
    }

    public int action(int code) {
        return map.getOrDefault(code, -1);
    }

    /** A key that is already bound moves to the new action. */
    public void set(int code, int action) {
        map.put(code, action);
    }

    public void clear(int action) {
        map.values().removeIf(a -> a == action);
    }

    public List<Integer> keysFor(int action) {
        List<Integer> l = new ArrayList<>();
        for (Map.Entry<Integer, Integer> e : map.entrySet())
            if (e.getValue() == action) l.add(e.getKey());
        return l;
    }

    public String toText() {
        StringBuilder s = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : map.entrySet())
            s.append(s.length() == 0 ? "" : ",")
                    .append(e.getKey())
                    .append(':')
                    .append(e.getValue());
        return s.toString();
    }
}
