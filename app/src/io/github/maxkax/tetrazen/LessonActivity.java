package io.github.maxkax.tetrazen;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.maxkax.tetrazen.core.Lesson;
import io.github.maxkax.tetrazen.core.Piece;
import io.github.maxkax.tetrazen.render.BoardRenderer;
import io.github.maxkax.tetrazen.render.PiecePainter;

public final class LessonActivity extends BaseActivity {
    private static final int[] NAMES = {R.string.t_stage_1, R.string.t_stage_2};
    private static final int[] DESCRIPTIONS = {R.string.t_about_1, R.string.t_about_2};

    /** lesson is the side being practised. */
    private Lesson normal, lesson;

    private LinearLayout exercises;
    private String lastTag;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lesson = normal = Lessons.loadFrom(this, getIntent().getStringExtra("id"));
        if (normal.canMirror() && Lessons.mirrored(this, normal.id)) lesson = normal.mirror();
        String language = Lessons.language(this);
        LinearLayout l = page();
        l.addView(title(lesson.title.in(language), 28, TEXT));
        for (Lesson.Section a : lesson.introduction) {
            if (a.image != null) {
                l.addView(new StepView(this, a.image), fullWidth(dp(16)));
                continue;
            }
            TextView t = text(a.text.in(language), 17, MUTED);
            t.setLineSpacing(dp(4), 1);
            l.addView(t, fullWidth(dp(16)));
        }
        for (String q : lesson.sources)
            l.addView(
                    linkButton(getString(R.string.t_guide, Lesson.page(q)), q),
                    fullWidth(dp(q.equals(lesson.sources.get(0)) ? 20 : 10)));
        l.addView(title(getString(R.string.t_practice), 20, ACCENT), fullWidth(dp(32)));
        for (int i = 0; i < lesson.stageCount(); i++) {
            TextView t =
                    text(
                            (lesson.stageCount() > 1 ? getString(NAMES[i]) + ": " : "")
                                    + getString(DESCRIPTIONS[i]),
                            16,
                            MUTED);
            l.addView(t, fullWidth(dp(6)));
        }
        exercises = new LinearLayout(this);
        exercises.setOrientation(LinearLayout.VERTICAL);
        l.addView(exercises);
    }

    @Override
    protected void onResume() {
        super.onResume();
        show();
        View f = lastTag == null ? null : exercises.findViewWithTag(lastTag);
        if (f != null) f.requestFocus();
    }

    private void show() {
        exercises.removeAllViews();
        String language = Lessons.language(this);
        if (normal.canMirror()) {
            LinearLayout z = new LinearLayout(this);
            selection(
                    z, getString(R.string.t_normal), !lesson.mirrored, "page0", () -> page(false));
            selection(
                    z, getString(R.string.t_mirrored), lesson.mirrored, "page1", () -> page(true));
            exercises.addView(z, fullWidth(dp(20)));
        }
        if (lesson.mirrored) {
            exercises.addView(
                    text(getString(R.string.t_mirrored_note), 16, MUTED), fullWidth(dp(12)));
            // The introduction above stays as it is, so show the first step mirrored here.
            if (!lesson.introduction.isEmpty())
                exercises.addView(
                        new StepView(this, lesson.introduction.get(0).image), fullWidth(dp(12)));
        }
        for (int k = 0; k < lesson.courses.size(); k++) {
            String course = lesson.courses.get(k).title.in(language);
            // With only one stage the course itself is the button.
            if (lesson.stageCount() == 1) {
                stage(k, 1, course, k == 0 ? 20 : 8);
                continue;
            }
            exercises.addView(title(course, 19, TEXT), fullWidth(dp(24)));
            for (int s = 1; s <= lesson.stageCount(); s++) stage(k, s, getString(NAMES[s - 1]), 8);
        }
    }

    private void page(boolean mirrored) {
        if (mirrored == lesson.mirrored) return;
        Lessons.choose(this, normal.id, mirrored);
        lesson = mirrored ? normal.mirror() : normal;
        show();
        exercises.findViewWithTag(mirrored ? "page1" : "page0").requestFocus();
    }

    private void stage(int k, int s, String name, int spacing) {
        boolean done = Lessons.isDone(this, lesson, k, s),
                unlocked = s == 1 || done || Lessons.isDone(this, lesson, k, s - 1);
        TextView t =
                button(
                        (done ? "✓  " : "") + name,
                        false,
                        () -> {
                            lastTag = k + "/" + s;
                            startActivity(
                                    new Intent(this, ExerciseActivity.class)
                                            .putExtra("id", lesson.id)
                                            .putExtra("mirrored", lesson.mirrored)
                                            .putExtra("course", k)
                                            .putExtra("stage", s));
                        });
        t.setTag(k + "/" + s);
        if (done) t.setTextColor(ACCENT);
        if (!unlocked) {
            t.setEnabled(false);
            t.setFocusable(false);
            t.setTextColor(0xFF949BAC);
            t.setBackground(surface(0xFF171A23));
            t.setContentDescription(name + ". " + getString(R.string.t_locked));
        }
        exercises.addView(t, fullWidth(dp(spacing)));
    }

    /** Position as an image, rows from top to bottom. */
    private static final class StepView extends View {
        private final AndroidCanvas l = new AndroidCanvas();
        private final String[] rows;

        StepView(Context c, String[] rows) {
            super(c);
            this.rows = rows;
        }

        private float cell(int width) {
            return Math.min(width / 10f, 26 * getResources().getDisplayMetrics().density);
        }

        @Override
        protected void onMeasure(int w, int h) {
            int b = MeasureSpec.getSize(w);
            setMeasuredDimension(b, Math.round(cell(b) * (rows.length + 1)));
        }

        @Override
        protected void onDraw(Canvas c) {
            float g = cell(getWidth()), x0 = (getWidth() - 10 * g) / 2;
            l.on(c).rect(x0, 0, x0 + 10 * g, getHeight(), BoardRenderer.FIELD);
            for (int y = 0; y < rows.length; y++)
                for (int x = 0; x < 10; x++) {
                    char z = rows[y].charAt(x);
                    if (z != '.')
                        PiecePainter.block(
                                l,
                                Math.max(0, Piece.NAMES.indexOf(z)),
                                x0 + x * g,
                                (y + 1) * g,
                                g,
                                z == '#');
                }
        }
    }
}
