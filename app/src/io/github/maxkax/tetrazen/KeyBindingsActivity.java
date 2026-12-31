package io.github.maxkax.tetrazen;

import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.maxkax.tetrazen.core.KeyBindings;

public final class KeyBindingsActivity extends BaseActivity {
    static final int[] NAMES = {
        R.string.a_left,
        R.string.a_right,
        R.string.a_soft,
        R.string.a_hard,
        R.string.a_ccw,
        R.string.a_cw,
        R.string.a_180,
        R.string.a_hold,
        R.string.a_pause,
        R.string.a_new
    };
    private LinearLayout l, question;
    private int action = -1;
    private boolean controller, waitForNeutral;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        l = page();
        question = new LinearLayout(this);
        question.setOrientation(LinearLayout.VERTICAL);
        question.setGravity(Gravity.CENTER);
        question.setPadding(dp(40), 0, dp(40), 0);
        question.setBackgroundColor(0xF50E1016);
        question.setClickable(true);
        question.setVisibility(View.GONE);
        addContentView(question, new FrameLayout.LayoutParams(-1, -1));
        buildPage(null);
    }

    private void buildPage(String focus) {
        l.removeAllViews();
        l.addView(title(getString(R.string.m_title), 28, TEXT));
        l.addView(text(getString(R.string.m_hint), 16, MUTED), fullWidth(dp(8)));
        for (int g = 0; g < 2; g++) {
            boolean c = g == 1;
            KeyBindings b = InputMapper.loadFrom(this, c);
            l.addView(
                    title(getString(c ? R.string.m_controller : R.string.m_keyboard), 20, ACCENT),
                    fullWidth(dp(28)));
            for (int a = 0; a < NAMES.length; a++) {
                int index = a;
                LinearLayout z = new LinearLayout(this);
                z.setGravity(Gravity.CENTER_VERTICAL);
                z.setPadding(dp(12), dp(8), dp(12), dp(8));
                z.setMinimumHeight(dp(52));
                z.setBackground(pressable(BUTTON));
                z.setFocusable(true);
                z.setTag(g + ":" + a);
                z.setOnClickListener(v -> ask(index, c));
                z.addView(
                        text(getString(NAMES[a]), 17, TEXT),
                        new LinearLayout.LayoutParams(0, -2, 1));
                TextView t = title(InputMapper.names(this, b.keysFor(a)), 17, MUTED);
                t.setGravity(Gravity.END);
                z.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
                l.addView(z, fullWidth(dp(8)));
            }
            l.addView(
                    button(
                            getString(c ? R.string.m_reset_controller : R.string.m_reset_keyboard),
                            false,
                            () -> {
                                KeyBindings n = new KeyBindings(c, null);
                                InputMapper.store(this, c, n);
                                buildPage(null);
                            }),
                    fullWidth(dp(12)));
        }
        View f = focus == null ? null : l.findViewWithTag(focus);
        if (f != null) f.requestFocus();
    }

    private void ask(int a, boolean c) {
        action = a;
        controller = c;
        waitForNeutral = true;
        question.removeAllViews();
        TextView t = title(getString(NAMES[a]), 28, TEXT);
        t.setGravity(Gravity.CENTER);
        question.addView(t, fullWidth(0));
        TextView u = text(getString(c ? R.string.m_press_button : R.string.m_press_key), 18, MUTED);
        u.setGravity(Gravity.CENTER);
        question.addView(u, fullWidth(dp(12)));
        question.addView(
                button(
                        getString(R.string.m_clear),
                        false,
                        () -> {
                            KeyBindings b = InputMapper.loadFrom(this, controller);
                            b.clear(action);
                            InputMapper.store(this, controller, b);
                            closeQuestion();
                        }),
                fullWidth(dp(28)));
        question.addView(
                button(getString(R.string.m_cancel), false, this::closeQuestion),
                fullWidth(dp(12)));
        question.setVisibility(View.VISIBLE);
    }

    private void closeQuestion() {
        String f = (controller ? 1 : 0) + ":" + action;
        action = -1;
        question.setVisibility(View.GONE);
        buildPage(f);
    }

    private void take(int code) {
        KeyBindings b = InputMapper.loadFrom(this, controller);
        b.set(code, action);
        InputMapper.store(this, controller, b);
        closeQuestion();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (action < 0) return super.dispatchKeyEvent(e);
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP) closeQuestion();
            return true;
        }
        if (e.isSystem() || k == KeyEvent.KEYCODE_UNKNOWN) return super.dispatchKeyEvent(e);
        // Take the key on release, otherwise the same key would press the row again.
        // Ignore the release of the key that opened this question.
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
            waitForNeutral = false;
        else if (e.getAction() == KeyEvent.ACTION_UP
                && !waitForNeutral
                && InputMapper.fromController(e) == controller) take(k);
        return true;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (action < 0 || !InputMapper.isAxis(e)) return super.dispatchGenericMotionEvent(e);
        if (controller)
            for (int c = KeyEvent.KEYCODE_DPAD_UP; c <= KeyEvent.KEYCODE_DPAD_RIGHT; c++)
                if (InputMapper.pressed(e, c)) {
                    take(c);
                    break;
                }
        return true;
    }
}
