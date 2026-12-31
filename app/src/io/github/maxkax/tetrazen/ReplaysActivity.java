package io.github.maxkax.tetrazen;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import io.github.maxkax.tetrazen.core.Game;
import io.github.maxkax.tetrazen.core.Mode;
import io.github.maxkax.tetrazen.core.Replay;
import io.github.maxkax.tetrazen.core.Replays;
import io.github.maxkax.tetrazen.core.Tetrio;

import java.io.IOException;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;

public final class ReplaysActivity extends BaseActivity {
    private static final int IMPORT = 1;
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
        l.removeAllViews();
        l.addView(title(getString(R.string.replays), 28, TEXT));
        l.addView(
                text(getString(R.string.replays_about, Replays.KEEP), 16, MUTED), fullWidth(dp(4)));
        l.addView(
                button(
                        getString(R.string.replay_import),
                        false,
                        () ->
                                startActivityForResult(
                                        new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                                .addCategory(Intent.CATEGORY_OPENABLE)
                                                .setType("*/*"),
                                        IMPORT)),
                fullWidth(dp(16)));
        List<Replays.Item> all = replays(this).list();
        if (all.isEmpty())
            l.addView(text(getString(R.string.replays_none), 17, TEXT), fullWidth(dp(28)));
        for (Replays.Item e : all) l.addView(line(e), fullWidth(dp(10)));
    }

    /** "40 Lines · 0:52.310" or "VS · Me 3 : 1 Bot 5" */
    static String result(BaseActivity c, Replay a) {
        if (a.mode == Mode.VS)
            return a.names[0] + " " + a.wins[0] + " : " + a.wins[1] + " " + a.names[1];
        if (a.mode.needsGoal() && a.end != Game.GOAL) return c.getString(R.string.over);
        return RoundStore.value(c, a.mode, a.mode == Mode.LINES40 ? a.time : a.score);
    }

    private LinearLayout line(Replays.Item e) {
        LinearLayout z = new LinearLayout(this);
        z.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setPadding(dp(16), dp(10), dp(16), dp(10));
        left.setMinimumHeight(dp(72));
        left.setBackground(pressable(BUTTON));
        left.setFocusable(true);
        left.setOnClickListener(v -> ReplayActivity.show(this, e.id));
        left.addView(
                title(
                        getString(RoundStore.name(e.header.mode))
                                + "  ·  "
                                + result(this, e.header),
                        17,
                        TEXT));
        String s =
                DateFormat.getDateTimeInstance(
                                DateFormat.MEDIUM,
                                DateFormat.SHORT,
                                getResources().getConfiguration().getLocales().get(0))
                        .format(new Date(e.header.date));
        if (e.best()) s += "  ·  " + getString(R.string.replay_best);
        if (e.imported()) s += "  ·  " + getString(R.string.replay_imported);
        if (e.header.continued) s += "  ·  " + getString(R.string.replay_continued_short);
        left.addView(text(s, 14, MUTED));
        z.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
        TextView f =
                button(
                        e.favorite() ? "★" : "☆",
                        false,
                        () -> {
                            replays(this).favorite(e, !e.favorite());
                            buildPage();
                        });
        f.setTextSize(24);
        f.setTextColor(e.favorite() ? 0xFFF2CC30 : TEXT);
        f.setContentDescription(getString(R.string.replay_favorite));
        f.setSelected(e.favorite());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(56), -1);
        p.leftMargin = dp(8);
        z.addView(f, p);
        return z;
    }

    @Override
    protected void onActivityResult(int what, int result, Intent i) {
        if (what != IMPORT || result != RESULT_OK || i == null || i.getData() == null) return;
        Toast.makeText(this, R.string.replay_checking, Toast.LENGTH_SHORT).show();
        Uri file = i.getData();
        new Thread(
                        () -> {
                            int text = importFile(file);
                            runOnUiThread(() -> showResult(text));
                        })
                .start();
    }

    /** Returns the message to show. */
    private int importFile(Uri file) {
        try {
            Replays r = replays(this);
            String text =
                    Replays.text(getContentResolver().openInputStream(file), Replay.MAX_CHARS);
            if (r.importReplay(text) < 0) return R.string.replay_not_saved;
            return r.scoreDiffers ? R.string.replay_import_score : R.string.replay_import_ok;
        } catch (Replay.OtherVersion e) {
            return R.string.replay_other_version;
        } catch (Tetrio.Unsupported e) {
            switch (e.reason) {
                case QUICK_PLAY:
                    return R.string.replay_quick_play;
                case RULES:
                    return R.string.replay_other_rules;
                default:
                    return R.string.replay_differs;
            }
        } catch (IOException | RuntimeException e) {
            return R.string.replay_broken;
        }
    }

    private void showResult(int text) {
        if (isDestroyed()) return;
        // Android cuts toasts after two lines.
        if (getString(text).length() > 60)
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setMessage(text)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        else Toast.makeText(this, text, Toast.LENGTH_LONG).show();
        buildPage();
    }
}
