package io.github.maxkax.tetrazen;

import android.content.Intent;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.maxkax.tetrazen.core.Replay;
import io.github.maxkax.tetrazen.render.Settings;

public final class SettingsActivity extends SettingsPage {
    @Override
    void content() {
        list.addView(title(getString(R.string.settings), 28, TEXT));
        languagePicker();
        b.group(R.string.s_display);
        b.choice(
                R.string.s_next_place,
                "nextPosition",
                e.nextPosition,
                R.string.s_right,
                R.string.s_top);
        b.slider(R.string.s_next, "next", e.next, 1, 6, 1, String::valueOf);
        b.toggle(R.string.s_ghost_show, "ghost", e.ghost);
        b.group(R.string.s_control);
        b.softDrop(e.softDrop);
        b.slider(R.string.s_sensitivity, "sensitivity", e.sensitivity, 50, 250, 10, v -> v + " %");
        b.toggle(R.string.s_arrows, "arrows", e.arrows);
        list.addView(
                button(
                        getString(R.string.s_mapping),
                        false,
                        () -> startActivity(new Intent(this, KeyBindingsActivity.class))),
                fullWidth(dp(12)));
        b.group(R.string.s_feedback);
        b.slider(R.string.s_music, "music", e.music, 0, 100, 5, this::percent);
        b.slider(R.string.s_sounds, "sounds", e.soundVolume, 0, 100, 5, this::percent);
        b.group(R.string.vs);
        b.choice(
                R.string.s_opponent,
                "opponentPosition",
                e.opponentPosition,
                R.string.s_right,
                R.string.s_top);
        if (e.opponentPosition == Settings.RIGHT && e.nextPosition == Settings.RIGHT)
            b.addNote(R.string.s_opponent_note);
        name();
        list.addView(
                button(
                        getString(R.string.s_advanced),
                        false,
                        () -> startActivity(new Intent(this, AdvancedSettingsActivity.class))),
                fullWidth(dp(32)));
        b.addNote(R.string.s_advanced_note);
        b.addNote(R.string.s_modes_note);
    }

    private String percent(int v) {
        return v == 0 ? getString(R.string.s_off) : v + " %";
    }

    private void languagePicker() {
        b.group(R.string.language);
        String s = language(this);
        LinearLayout z = new LinearLayout(this);
        for (int i = -1; i < LANGUAGES.length; i++) {
            String language = i < 0 ? "" : LANGUAGES[i];
            selection(
                    z,
                    getString(i < 0 ? R.string.language_device : LANGUAGE_NAMES[i]),
                    language.equals(s),
                    "language" + i,
                    () -> {
                        generalPrefs(this).edit().putString("language", language).apply();
                        recreate();
                    });
        }
        list.addView(z, fullWidth(dp(8)));
    }

    private void name() {
        TextView t = text(getString(R.string.s_name), 17, TEXT);
        t.setPadding(0, dp(12), 0, dp(8));
        list.addView(t);
        EditText n = input(e.name, getString(R.string.name_phone));
        n.setTag("name");
        n.setContentDescription(getString(R.string.s_name));
        n.setFilters(new InputFilter[] {new InputFilter.LengthFilter(20)});
        n.addTextChangedListener(
                new TextWatcher() {
                    @Override
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

                    @Override
                    public void onTextChanged(CharSequence s, int a, int b, int c) {}

                    @Override
                    public void afterTextChanged(Editable s) {
                        p.edit().putString("name", Replay.name(s.toString())).apply();
                    }
                });
        list.addView(n, fullWidth(0));
    }
}
