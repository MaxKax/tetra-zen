package io.github.maxkax.tetrazen;

import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Insets;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.maxkax.tetrazen.core.KeyBindings;
import io.github.maxkax.tetrazen.core.Options;

import java.util.function.LongFunction;

abstract class PlayActivity extends BaseActivity implements GameView.Frame {
    final Options opt = new Options();
    private final InputMapper input = new InputMapper(this::onKey);
    GameView view;
    LinearLayout sheet;
    private ScrollView scroller;

    /** Last input used: 0 touch, 1 keyboard, 2 controller. */
    private int device;

    /** No input counts until then, so a last key press doesn't dismiss the result. */
    private long lockedUntil;

    /** The sheet is a pause, so the pause key resumes. */
    private boolean paused;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        view = new GameView(this, this);
        FrameLayout f = new FrameLayout(this);
        f.addView(view);
        sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setGravity(Gravity.CENTER);
        sheet.setPadding(dp(40), dp(40), dp(40), dp(40));
        scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        scroller.setFocusable(false);
        scroller.setDefaultFocusHighlightEnabled(false);
        scroller.setBackgroundColor(0xF00E1016);
        scroller.setClickable(true);
        scroller.setVisibility(View.GONE);
        scroller.addView(sheet, column());
        f.addView(scroller, -1, -1);
        setContentView(f);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setNavigationBarColor(0);
        getWindow().setNavigationBarContrastEnforced(false);
        f.setOnApplyWindowInsetsListener(
                (v, i) -> {
                    Insets s = i.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout());
                    view.margins(
                            Math.max(s.top, dp(8)),
                            Math.max(
                                    s.bottom,
                                    i.getInsets(WindowInsets.Type.navigationBars()).bottom));
                    return i;
                });
        settings().applyTo(opt);
    }

    abstract String name();

    @Override
    protected void onStart() {
        super.onStart();
        if (sheetOpen()) Music.duck(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        input.loadFrom(this);
        fullscreen();
    }

    @Override
    protected void onPause() {
        super.onPause();
        pause();
    }

    @Override
    public void onWindowFocusChanged(boolean on) {
        super.onWindowFocusChanged(on);
        if (on) fullscreen();
        else pause();
    }

    @Override
    public void onBackPressed() {
        if (view.asking()) view.dismissQuestion();
        else if (!sheetOpen()) pause();
        else if (paused) keepPlaying();
        else super.onBackPressed();
    }

    private void fullscreen() {
        WindowInsetsController w = getWindow().getInsetsController();
        if (w == null) return;
        // Keep the navigation bar, otherwise the first back gesture only shows the bars.
        w.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        w.hide(WindowInsets.Type.statusBars());
    }

    final boolean sheetOpen() {
        return scroller.getVisibility() == View.VISIBLE;
    }

    @Override
    public void pause() {
        // A finished round can't be paused, show the result right away.
        if (sheetOpen() || view.skipEnding()) return;
        pauseWithSheet(name(), getString(R.string.paused), getString(R.string.home));
    }

    final void pauseWithSheet(String big, String small, String leaving) {
        openSheet(false);
        paused = true;
        heading(big, small);
        TextView w = button(getString(R.string.resume), true, this::keepPlaying);
        sheet.addView(w, fullWidth(dp(28)));
        modeOptions();
        sheet.addView(
                button(
                        getString(R.string.settings),
                        false,
                        () -> startActivity(new Intent(this, SettingsActivity.class))),
                fullWidth(dp(12)));
        sheet.addView(button(leaving, false, this::mainMenu), fullWidth(dp(12)));
        TextView h = text(help(), 16, MUTED);
        h.setLineSpacing(dp(4), 1);
        sheet.addView(h, fullWidth(dp(28)));
        w.requestFocus();
    }

    void modeOptions() {}

    private String help() {
        if (device == 0) return getString(R.string.help);
        StringBuilder s = new StringBuilder();
        for (int a = 0; a < KeyBindings.PAUSE; a++)
            s.append(a == 0 ? "" : "\n")
                    .append(getString(KeyBindingsActivity.NAMES[a]))
                    .append(": ")
                    .append(input.names(this, a, device == 2));
        return s.toString();
    }

    @Override
    public String keysFor(int action) {
        return device == 0 ? "" : input.names(this, action, device == 2);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        view.release();
    }

    final void openSheet(boolean guarded) {
        view.setRunning(false);
        Music.duck(true);
        input.releaseAll();
        paused = false;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        sheet.removeAllViews();
        scroller.setVisibility(View.VISIBLE);
        // The ending title must not shine through behind a result.
        scroller.setBackgroundColor(guarded ? BACKGROUND : 0xF00E1016);
        scroller.animate().cancel();
        scroller.setAlpha(1);
        if (guarded && animates()) {
            scroller.setAlpha(0);
            scroller.animate().alpha(1).setDuration(220);
        }
        scroller.scrollTo(0, 0);
        if (guarded) lockedUntil = SystemClock.uptimeMillis() + 800;
    }

    final void keepPlaying() {
        scroller.setVisibility(View.GONE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view.setRunning(true);
        Music.duck(false);
    }

    static boolean animates() {
        return ValueAnimator.areAnimatorsEnabled();
    }

    final void heading(String big, String small) {
        heading(big, small, TEXT);
    }

    final void heading(String big, String small, int color) {
        TextView t = title(big, 34, color);
        t.setGravity(Gravity.CENTER);
        sheet.addView(t, fullWidth(0));
        TextView u = text(small, 17, MUTED);
        u.setGravity(Gravity.CENTER);
        if (!small.isEmpty()) sheet.addView(u, fullWidth(dp(4)));
    }

    final TextView countUp(float g, long value, LongFunction<String> text) {
        TextView t = title(text.apply(value), g, TEXT);
        t.setGravity(Gravity.CENTER);
        if (!animates() || value <= 0) return t;
        t.setText(text.apply(0));
        ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(600);
        a.setStartDelay(150);
        a.setInterpolator(new DecelerateInterpolator(2));
        a.addUpdateListener(
                x -> {
                    double part = (float) x.getAnimatedValue();
                    boolean done = x.getAnimatedFraction() >= 1;
                    t.setText(text.apply(done ? value : (long) (value * part)));
                });
        a.start();
        return t;
    }

    final void flash(TextView t) {
        if (!animates()) return;
        t.setAlpha(0);
        t.setScaleX(0.8f);
        t.setScaleY(0.8f);
        t.animate()
                .alpha(1)
                .scaleX(1.12f)
                .scaleY(1.12f)
                .setStartDelay(700)
                .setDuration(220)
                .withEndAction(
                        () -> t.animate().scaleX(1).scaleY(1).setStartDelay(0).setDuration(260));
    }

    private void onKey(int action, boolean down) {
        if (action == KeyBindings.PAUSE) {
            if (down) {
                if (view.asking()) view.dismissQuestion();
                else pause();
            }
        } else view.onKey(action, down);
    }

    private boolean locked() {
        return sheetOpen() && SystemClock.uptimeMillis() < lockedUntil;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        device = 0;
        return locked() || super.dispatchTouchEvent(e);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (locked()) return true;
        if (e.getKeyCode() != KeyEvent.KEYCODE_BACK) device = InputMapper.fromController(e) ? 2 : 1;
        if (!sheetOpen()) {
            if (input.onKey(e)) return true;
        } else if (paused
                && e.getAction() == KeyEvent.ACTION_DOWN
                && e.getRepeatCount() == 0
                && input.action(e) == KeyBindings.PAUSE) {
            keepPlaying();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (InputMapper.isAxis(e)) device = 2;
        if (!sheetOpen() && input.handleAxes(e)) return true;
        return super.dispatchGenericMotionEvent(e);
    }
}
