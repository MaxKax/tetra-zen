package io.github.maxkax.tetrazen;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import io.github.maxkax.tetrazen.core.KeyBindings;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class InputMapper {
    interface Target {
        void onKey(int action, boolean down);
    }

    private final Target target;
    private KeyBindings keyboard = new KeyBindings(false, null),
            controller = new KeyBindings(true, null);

    /** Pressed key (offset for controllers) and its action. */
    private final Map<Integer, Integer> down = new HashMap<>();

    private static final int OFFSET = 100000, AXIS = 200000;

    InputMapper(Target target) {
        this.target = target;
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("key_bindings", 0);
    }

    static KeyBindings loadFrom(Context c, boolean controller) {
        return new KeyBindings(
                controller, prefs(c).getString(controller ? "controller" : "keyboard", null));
    }

    static void store(Context c, boolean controller, KeyBindings b) {
        prefs(c).edit().putString(controller ? "controller" : "keyboard", b.toText()).apply();
    }

    void loadFrom(Context c) {
        keyboard = loadFrom(c, false);
        controller = loadFrom(c, true);
    }

    /** D-pad and arrow keys share key codes, so the device decides. */
    static boolean fromController(KeyEvent e) {
        InputDevice d = e.getDevice();
        int q = e.getSource() | (d == null ? 0 : d.getSources());
        return (q & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (q & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }

    static String names(Context c, List<Integer> codes) {
        StringBuilder s = new StringBuilder();
        for (int k : codes) s.append(s.length() == 0 ? "" : ", ").append(name(k));
        return s.length() == 0 ? c.getString(R.string.m_none) : s.toString();
    }

    private static String name(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP:
                return "↑";
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return "↓";
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return "←";
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return "→";
            case KeyEvent.KEYCODE_ESCAPE:
                return "Esc";
        }
        String n =
                KeyEvent.keyCodeToString(code)
                        .replace("KEYCODE_", "")
                        .replace("BUTTON_", "")
                        .replace('_', ' ');
        return n.length() < 3 ? n : n.charAt(0) + n.substring(1).toLowerCase(Locale.ROOT);
    }

    String names(Context c, int action, boolean controller) {
        return names(c, (controller ? this.controller : keyboard).keysFor(action));
    }

    int action(KeyEvent e) {
        return (fromController(e) ? controller : keyboard).action(e.getKeyCode());
    }

    boolean onKey(KeyEvent e) {
        int a = action(e);
        int key = e.getKeyCode() + (fromController(e) ? OFFSET : 0);
        if (e.getAction() == KeyEvent.ACTION_UP) return release(key) || a >= 0;
        if (a < 0) return false;
        if (e.getRepeatCount() == 0) press(key, a);
        return true;
    }

    private void press(int key, int a) {
        if (down.containsKey(key)) return;
        down.put(key, a);
        target.onKey(a, true);
    }

    private boolean release(int key) {
        Integer a = down.remove(key);
        if (a == null) return false;
        target.onKey(a, false);
        return true;
    }

    void releaseAll() {
        down.clear();
    }

    /** Hat axes: 19 up, 20 down, 21 left, 22 right. The stick only moves sideways. */
    static boolean pressed(MotionEvent e, int code) {
        float hx = e.getAxisValue(MotionEvent.AXIS_HAT_X),
                hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y),
                x = e.getAxisValue(MotionEvent.AXIS_X);
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP:
                return hy < -0.5f;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return hy > 0.5f;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return hx < -0.5f || x < -0.5f;
            default:
                return hx > 0.5f || x > 0.5f;
        }
    }

    static boolean isAxis(MotionEvent e) {
        return e.isFromSource(InputDevice.SOURCE_JOYSTICK)
                && e.getAction() == MotionEvent.ACTION_MOVE;
    }

    boolean handleAxes(MotionEvent e) {
        if (!isAxis(e)) return false;
        for (int c = KeyEvent.KEYCODE_DPAD_UP; c <= KeyEvent.KEYCODE_DPAD_RIGHT; c++) {
            int a = controller.action(c);
            if (pressed(e, c)) {
                if (a >= 0) press(AXIS + c, a);
            } else release(AXIS + c);
        }
        return true;
    }
}
