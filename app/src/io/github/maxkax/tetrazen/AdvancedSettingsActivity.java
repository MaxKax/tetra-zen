package io.github.maxkax.tetrazen;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;
import android.widget.TextView;

import io.github.maxkax.tetrazen.core.Piece;
import io.github.maxkax.tetrazen.render.PiecePainter;

public final class AdvancedSettingsActivity extends SettingsPage {
    private View preview;
    private boolean sure;

    @Override
    void changed() {
        if (preview != null) preview.invalidate();
    }

    @Override
    void content() {
        sure = false;
        preview = null;
        list.addView(title(getString(R.string.s_advanced), 28, TEXT));
        b.group(R.string.s_gestures);
        b.slider(R.string.s_soft_way, "softDistance", e.softDistance, 16, 64, 1, v -> v + " dp");
        b.slider(R.string.s_hard_way, "hardDistance", e.hardDistance, 16, 160, 1, v -> v + " dp");
        b.slider(R.string.s_hard_speed, "hardSpeed", e.hardSpeed, 400, 2500, 100, v -> v + " dp/s");
        b.addNote(R.string.s_hard_note);
        b.group(R.string.s_buttons);
        b.slider(R.string.s_das, "das", e.das, 50, 300, 1, v -> v + " ms");
        b.slider(
                R.string.s_arr,
                "arr",
                e.arr,
                0,
                100,
                1,
                v -> v == 0 ? getString(R.string.s_instant) : v + " ms");
        b.group(R.string.s_drop);
        b.slider(R.string.s_delay, "pause", e.pause, 0, 200, 10, v -> v + " ms");
        if (e.ghost) {
            b.group(R.string.s_ghost);
            preview = new Preview(this);
            list.addView(preview, -1, dp(84));
            b.choice(
                    R.string.s_style,
                    "ghostStyle",
                    e.ghostStyle,
                    R.string.s_outline,
                    R.string.s_filled,
                    R.string.s_both);
            b.slider(R.string.s_opacity, "ghostOpacity", e.ghostOpacity, 10, 100, 5, v -> v + " %");
            b.choice(
                    R.string.s_color,
                    "ghostColor",
                    e.ghostColor,
                    R.string.s_like_piece,
                    R.string.s_white,
                    R.string.s_gray);
        }
        b.group(R.string.s_field);
        b.toggle(R.string.s_grid, "grid", e.grid);
        b.toggle(R.string.s_effects, "effects", e.effects);
        if (e.soundVolume > 0) {
            b.group(R.string.s_sounds);
            b.toggle(R.string.s_sound_pieces, "pieceSounds", e.pieceSounds);
            b.toggle(R.string.s_sound_clears, "clearSounds", e.clearSounds);
            b.toggle(R.string.s_sound_training, "trainingSounds", e.trainingSounds);
        }
        TextView[] z = new TextView[1];
        z[0] =
                button(
                        getString(R.string.s_reset),
                        false,
                        () -> {
                            if (!sure) {
                                sure = true;
                                z[0].setText(R.string.s_reset_sure);
                                return;
                            }
                            p.edit().clear().apply();
                            buildPage();
                            scrollToTop();
                        });
        list.addView(z[0], fullWidth(dp(32)));
        b.addNote(R.string.s_reset_note);
    }

    private final class Preview extends View {
        private final AndroidCanvas l = new AndroidCanvas();

        Preview(Context c) {
            super(c);
            setBackground(surface(0xFF090A0E));
        }

        @Override
        protected void onDraw(Canvas c) {
            float g = dp(22), y = getHeight() / 2f + 2 * g;
            int[] types = {Piece.J, Piece.T, Piece.S};
            for (int i = 0; i < 3; i++)
                PiecePainter.ghost(
                        l.on(c), types[i], 0, getWidth() * (2 * i + 1) / 6f - 1.5f * g, y, g, e);
        }
    }
}
