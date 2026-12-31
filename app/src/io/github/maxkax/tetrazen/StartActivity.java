package io.github.maxkax.tetrazen;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.maxkax.tetrazen.core.Lesson;
import io.github.maxkax.tetrazen.core.Mode;

import java.util.List;
import java.util.Locale;

public final class StartActivity extends BaseActivity {
    private LinearLayout l;
    private String choice;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        l = page();
        l.setGravity(Gravity.CENTER_VERTICAL);
        if (b != null) choice = b.getString("choice");
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("choice", choice);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (generalPrefs(this).getBoolean("languageAsked", false)) modes();
        else askLanguage();
    }

    private void askLanguage() {
        if (choice == null) choice = deviceLanguage();
        // Show the texts in the language that is being picked.
        Configuration k = new Configuration();
        k.setLocale(Locale.forLanguageTag(choice));
        Context c = createConfigurationContext(k);
        l.removeAllViews();
        TextView t = title(getString(R.string.app_name), 40, TEXT);
        t.setGravity(Gravity.CENTER);
        l.addView(t);
        TextView f = text(c.getString(R.string.language_question), 18, MUTED);
        f.setGravity(Gravity.CENTER);
        l.addView(f, fullWidth(dp(16)));
        for (int i = 0; i < LANGUAGES.length; i++) {
            String s = LANGUAGES[i];
            boolean on = s.equals(choice);
            TextView z =
                    button(
                            (on ? "✓  " : "") + getString(LANGUAGE_NAMES[i]),
                            false,
                            () -> {
                                choice = s;
                                askLanguage();
                            });
            z.setSelected(on);
            z.setTextColor(on ? ACCENT : TEXT);
            l.addView(z, fullWidth(dp(i == 0 ? 28 : 12)));
        }
        TextView w =
                button(
                        c.getString(R.string.next),
                        true,
                        () -> {
                            // If the choice matches the device, keep following it later.
                            String language = choice.equals(deviceLanguage()) ? "" : choice;
                            generalPrefs(this)
                                    .edit()
                                    .putBoolean("languageAsked", true)
                                    .putString("language", language)
                                    .apply();
                            if (language.isEmpty()) modes();
                            else recreate();
                        });
        l.addView(w, fullWidth(dp(28)));
        w.requestFocus();
    }

    private void modes() {
        l.removeAllViews();
        TextView t = title(getString(R.string.app_name), 40, TEXT);
        t.setGravity(Gravity.CENTER);
        l.addView(t, fullWidth(0));
        LinearLayout zen =
                card(
                        getString(R.string.mode_zen),
                        getString(R.string.about_zen),
                        MUTED,
                        RoundStore.zenLevel(this, RoundStore.zen(this)[0]),
                        () -> launch(Mode.ZEN));
        l.addView(zen, fullWidth(dp(24)));
        for (Mode m : RoundStore.MODES) if (m != Mode.ZEN) l.addView(mode(m), fullWidth(dp(10)));
        l.addView(
                card(
                        getString(R.string.vs),
                        getString(R.string.vs_about),
                        MUTED,
                        "",
                        () -> startActivity(new Intent(this, VsActivity.class))),
                fullWidth(dp(10)));
        int done = 0, all = 0;
        for (Lesson k : Lessons.all(this)) {
            int[] f = Lessons.progress(this, k);
            done += f[0];
            all += f[1];
        }
        l.addView(
                card(
                        getString(R.string.training),
                        getString(
                                done == 0 ? R.string.about_training : R.string.done_of, done, all),
                        MUTED,
                        "",
                        () -> startActivity(new Intent(this, TrainingActivity.class))),
                fullWidth(dp(10)));
        LinearLayout z = new LinearLayout(this);
        beside(z, R.string.replays, ReplaysActivity.class);
        beside(z, R.string.settings, SettingsActivity.class);
        beside(z, R.string.about, AboutActivity.class);
        l.addView(z, fullWidth(dp(24)));
        zen.requestFocus();
    }

    private void beside(LinearLayout z, int name, Class<?> page) {
        TextView t = button(getString(name), false, () -> startActivity(new Intent(this, page)));
        t.setTextSize(16);
        t.setPadding(dp(4), dp(8), dp(4), dp(8));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, t.length() + 6);
        if (z.getChildCount() > 0) p.leftMargin = dp(10);
        z.addView(t, p);
    }

    private void launch(Mode m) {
        startActivity(new Intent(this, GameActivity.class).putExtra("mode", m.name()));
    }

    private LinearLayout mode(Mode m) {
        boolean running = RoundStore.loadFrom(this, m) != null;
        List<Long> b = RoundStore.bestValues(this, m).list();
        return card(
                getString(RoundStore.name(m)),
                getString(running ? R.string.saved_game : RoundStore.description(m)),
                running ? ACCENT : MUTED,
                b.isEmpty() ? "" : RoundStore.value(this, m, b.get(0)),
                () -> launch(m));
    }

    private LinearLayout card(String name, String text, int color, String value, Runnable task) {
        LinearLayout z = new LinearLayout(this);
        z.setGravity(Gravity.CENTER_VERTICAL);
        z.setPadding(dp(16), dp(10), dp(16), dp(10));
        z.setMinimumHeight(dp(72));
        z.setBackground(pressable(BUTTON));
        z.setFocusable(true);
        z.setOnClickListener(v -> task.run());
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(title(name, 22, TEXT));
        left.addView(text(text, 15, color));
        z.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
        if (!value.isEmpty()) z.addView(title(value, 20, TEXT));
        return z;
    }
}
