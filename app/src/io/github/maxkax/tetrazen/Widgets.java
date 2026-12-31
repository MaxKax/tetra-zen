package io.github.maxkax.tetrazen;

import android.content.SharedPreferences;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import io.github.maxkax.tetrazen.render.Settings;

import java.util.function.IntFunction;

/** Switches, choices and sliders that save right away. Used by the settings and the pause sheet. */
final class Widgets {
    private final BaseActivity b;
    private final LinearLayout list;
    private final SharedPreferences p;

    /** rebuild: the whole list has to be rebuilt, changed: only a value changed. */
    private final Runnable rebuild, changed;

    Widgets(BaseActivity b, LinearLayout list, Runnable rebuild, Runnable changed) {
        this.b = b;
        this.list = list;
        this.rebuild = rebuild;
        this.changed = changed;
        p = b.getSharedPreferences("settings", 0);
    }

    void group(int s) {
        TextView t = b.title(b.getString(s), 20, BaseActivity.ACCENT);
        t.setPadding(0, b.dp(28), 0, b.dp(4));
        list.addView(t);
    }

    void addNote(int s) {
        list.addView(
                b.text(b.getString(s), 15, BaseActivity.MUTED), BaseActivity.fullWidth(b.dp(4)));
    }

    void toggle(int name, String key, boolean on) {
        Switch s = new Switch(b);
        s.setText(name);
        s.setTextSize(17);
        s.setTextColor(BaseActivity.TEXT);
        s.setMinHeight(b.dp(52));
        s.setChecked(on);
        s.setTag(key);
        s.setOnCheckedChangeListener(
                (v, now) -> {
                    p.edit().putBoolean(key, now).apply();
                    list.post(rebuild);
                });
        list.addView(s, -1, -2);
    }

    void choice(int name, String key, int chosen, int... names) {
        TextView t = b.text(b.getString(name), 17, BaseActivity.TEXT);
        t.setPadding(0, b.dp(12), 0, b.dp(8));
        list.addView(t);
        LinearLayout z = new LinearLayout(b);
        for (int i = 0; i < names.length; i++) {
            int index = i;
            b.selection(
                    z,
                    b.getString(names[i]),
                    i == chosen,
                    key + i,
                    () -> {
                        p.edit().putInt(key, index).apply();
                        rebuild.run();
                    });
        }
        list.addView(z);
    }

    /** The last slider position means "instant" and is stored as 0. */
    void softDrop(int v) {
        int instant = Settings.SOFT_MAX + 1;
        slider(
                R.string.s_soft,
                "softDrop",
                v == 0 ? instant : v,
                Settings.SOFT_MIN,
                instant,
                1,
                i -> i == instant ? b.getString(R.string.s_instant) : i + "x");
    }

    void slider(
            int name,
            String key,
            int start,
            int min,
            int max,
            int stage,
            IntFunction<String> display) {
        LinearLayout z = new LinearLayout(b);
        z.setPadding(0, b.dp(12), 0, 0);
        int from = Math.max(min, Math.min(max, start));
        TextView w = b.text(display.apply(from), 17, BaseActivity.MUTED);
        z.addView(
                b.text(b.getString(name), 17, BaseActivity.TEXT),
                new LinearLayout.LayoutParams(0, -2, 1));
        z.addView(w);
        list.addView(z);
        SeekBar s = new SeekBar(b);
        s.setMax((max - min) / stage);
        s.setProgress((from - min) / stage);
        s.setContentDescription(b.getString(name));
        s.setPadding(b.dp(12), b.dp(12), b.dp(12), b.dp(12));
        s.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar r, int i, boolean byUser) {
                        int v = min + i * stage;
                        w.setText(display.apply(v));
                        p.edit()
                                .putInt(
                                        key,
                                        key.equals("softDrop") && v > Settings.SOFT_MAX ? 0 : v)
                                .apply();
                        changed.run();
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar r) {}

                    @Override
                    public void onStopTrackingTouch(SeekBar r) {}
                });
        LinearLayout r = new LinearLayout(b);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(
                step("−", R.string.s_less, name, () -> s.setProgress(s.getProgress() - 1)),
                b.dp(48),
                b.dp(48));
        r.addView(s, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(
                step("+", R.string.s_more, name, () -> s.setProgress(s.getProgress() + 1)),
                b.dp(48),
                b.dp(48));
        list.addView(r, BaseActivity.fullWidth(b.dp(4)));
    }

    private TextView step(String sign, int what, int name, Runnable task) {
        TextView t = b.button(sign, false, task);
        t.setTextSize(22);
        t.setMinHeight(0);
        t.setPadding(0, 0, 0, 0);
        t.setContentDescription(b.getString(what, b.getString(name)));
        return t;
    }

    void zen(Settings e) {
        toggle(R.string.s_no_gravity, "noGravity", e.noGravity);
        if (!e.noGravity) slider(R.string.s_speed, "level", e.level, 1, 20, 1, String::valueOf);
    }

    void marathon(Settings e) {
        slider(R.string.s_start_next, "marathonLevel", e.marathonLevel, 1, 15, 1, String::valueOf);
    }
}
