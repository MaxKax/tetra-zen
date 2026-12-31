package io.github.maxkax.tetrazen;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.maxkax.tetrazen.core.Bot;
import io.github.maxkax.tetrazen.render.Settings;

public final class VsActivity extends BaseActivity {
    static final int[] LENGTHS = {1, 3, 5, 7};
    private LinearLayout l;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        l = page();
    }

    @Override
    protected void onResume() {
        super.onResume();
        buildPage();
    }

    private void buildPage() {
        View f = getCurrentFocus();
        Object tag = f == null ? null : f.getTag();
        Settings e = settings();
        l.removeAllViews();
        l.addView(title(getString(R.string.vs), 28, TEXT));
        l.addView(text(getString(R.string.vs_text), 16, MUTED), fullWidth(dp(4)));
        heading(R.string.vs_length);
        LinearLayout z = new LinearLayout(this);
        for (int n : LENGTHS)
            selection(
                    z,
                    String.valueOf(n),
                    n == e.winsNeeded,
                    "wins" + n,
                    () -> set("winsNeeded", n));
        l.addView(z, fullWidth(dp(8)));
        heading(R.string.vs_ai);
        l.addView(text(getString(R.string.vs_ai_text), 16, MUTED), fullWidth(dp(2)));
        for (int r = 0; r < 2; r++) {
            LinearLayout s = new LinearLayout(this);
            for (int i = 1; i <= Bot.STAGES / 2; i++) {
                int n = r * Bot.STAGES / 2 + i;
                selection(
                        s, String.valueOf(n), n == e.botLevel, "bot" + n, () -> set("botLevel", n));
            }
            l.addView(s, fullWidth(dp(8)));
        }
        TextView started =
                button(
                        getString(R.string.vs_play, getString(R.string.vs_ai_name, e.botLevel)),
                        true,
                        () -> startActivity(new Intent(this, DuelActivity.class)));
        started.setTag("start");
        l.addView(started, fullWidth(dp(16)));
        heading(R.string.lan);
        l.addView(text(getString(R.string.lan_text), 16, MUTED), fullWidth(dp(2)));
        l.addView(
                button(
                        getString(R.string.lan_open),
                        false,
                        () -> startActivity(new Intent(this, LanActivity.class))),
                fullWidth(dp(12)));
        View v = tag == null ? started : l.findViewWithTag(tag);
        if (v != null) v.requestFocus();
    }

    private void heading(int s) {
        l.addView(title(getString(s), 20, ACCENT), fullWidth(dp(28)));
    }

    private void set(String name, int value) {
        getSharedPreferences("settings", 0).edit().putInt(name, value).apply();
        buildPage();
    }
}
