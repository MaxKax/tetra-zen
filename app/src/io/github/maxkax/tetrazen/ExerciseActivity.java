package io.github.maxkax.tetrazen;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

import io.github.maxkax.tetrazen.core.Board;
import io.github.maxkax.tetrazen.core.Lesson;
import io.github.maxkax.tetrazen.core.Training;
import io.github.maxkax.tetrazen.render.Sounds;

public final class ExerciseActivity extends PlayActivity {
    private static final int[] NAMES = {R.string.t_stage_1, R.string.t_stage_2};
    private Lesson lesson;
    private Training training;
    private int course;

    /** Next step after the praise, null while playing. */
    private Runnable afterwards;

    private long afterwardsAt;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        lesson = Lessons.loadFrom(this, getIntent().getStringExtra("id"));
        if (getIntent().getBooleanExtra("mirrored", false)) lesson = lesson.mirror();
        course = b == null ? getIntent().getIntExtra("course", 0) : b.getInt("course");
        startStage(
                Math.min(
                        lesson.stageCount(),
                        b == null ? getIntent().getIntExtra("stage", 1) : b.getInt("stage")),
                b == null ? 0 : b.getInt("phase"));
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("course", course);
        b.putInt("stage", training.stage);
        b.putInt("phase", training.phase());
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyOptions();
        view.settings(settings());
        updateHeader();
    }

    /**
     * The short pause between pieces belongs here, so the check runs before the next piece appears.
     */
    private void applyOptions() {
        settings().applyTo(opt);
        opt.pauseMs = 150;
    }

    @Override
    String name() {
        String s = lesson.title.in(Lessons.language(this));
        return lesson.mirrored ? getString(R.string.t_mirrored_name, s) : s;
    }

    private void startStage(int stage, int phase) {
        applyOptions();
        training = new Training(lesson.courses.get(course), stage, opt);
        if (phase > 0) training.begin(phase);
        afterwards = null;
        swapGame(new Board());
        keepPlaying();
    }

    /** Shows the new training game, the board morphs from the old one. */
    private void swapGame(Board old) {
        updateHeader();
        view.set(training.game(), settings(), 0);
        view.rebuild(old);
    }

    /** Long texts shrink until they fit into two lines. */
    private void updateHeader() {
        String text = training.currentPhase().text.in(Lessons.language(this));
        if (training.help() && !training.isFullyBuilt() && training.template() == null)
            text = getString(R.string.t_off_template);
        String stage =
                training.help()
                        ? getString(R.string.t_with_help)
                        : lesson.stageCount() > 1
                                ? getString(NAMES[training.stage - 1])
                                : courseName(course);
        view.exercise(
                training,
                (training.course.phases.size() > 1
                                ? getString(
                                                R.string.t_phase,
                                                training.phase() + 1,
                                                training.course.phases.size())
                                        + "  ·  "
                                : "")
                        + stage,
                text);
    }

    @Override
    public void newRound() {
        boolean noHelp = !training.help();
        Board old = training.game().board;
        training.restartStage();
        afterwards = null;
        swapGame(old);
        if (noHelp && training.help()) view.hint(getString(R.string.t_help_on), true);
        keepPlaying();
    }

    @Override
    public void finished() {}

    @Override
    public void checkRound() {
        if (afterwards != null) {
            if (System.currentTimeMillis() < afterwardsAt) return;
            Runnable d = afterwards;
            afterwards = null;
            view.post(d);
            return;
        }
        boolean noHelp = !training.help();
        int e = training.check();
        // The board may differ from the template that is shown.
        if (e != Training.NOTHING) updateHeader();
        switch (e) {
            case Training.WRONG:
                view.set(training.game(), settings(), 0);
                view.playRewind(training.rewind());
                view.hint(
                        getString(
                                noHelp && training.help()
                                        ? R.string.t_help_on
                                        : training.rewind().moveCount() > 1
                                                ? R.string.t_wrong_phase
                                                : R.string.t_wrong_piece),
                        false);
                view.sound(Sounds.WRONG);
                break;
            case Training.PHASE_DONE:
                praise(
                        R.string.t_right,
                        Sounds.CORRECT,
                        () -> {
                            Board old = training.game().board;
                            training.next();
                            swapGame(old);
                        });
                break;
            case Training.HELP_DONE:
                praise(
                        R.string.t_done_with_help,
                        Sounds.CORRECT,
                        () -> {
                            Board old = training.game().board;
                            training.withoutHelp();
                            swapGame(old);
                        });
                afterwardsAt += 2000;
                break;
            case Training.STAGE_DONE:
                Lessons.remember(this, lesson, course, training.stage);
                praise(R.string.t_right, Sounds.SUCCESS, this::showDone);
                view.ending(true, getString(R.string.t_right));
                afterwardsAt += 800;
                break;
        }
    }

    private void praise(int text, int sound, Runnable d) {
        view.hint(getString(text), true);
        view.postDelayed(() -> view.sound(sound), 350);
        afterwards = d;
        afterwardsAt = System.currentTimeMillis() + 500;
    }

    /** "Flat Top · From memory", the course only if there are several. */
    private String label(int[] n) {
        if (lesson.stageCount() == 1) return courseName(n[0]);
        return (lesson.courses.size() > 1 ? courseName(n[0]) + "  ·  " : "")
                + getString(NAMES[n[1] - 1]);
    }

    private String courseName(int k) {
        return lesson.courses.get(k).title.in(Lessons.language(this));
    }

    private void showDone() {
        int f = training.error();
        openSheet(true);
        int[] n = lesson.nextStage(course, training.stage);
        heading(
                getString(n == null ? R.string.t_lesson_done : R.string.t_stage_done),
                name() + "  ·  " + label(new int[] {course, training.stage}),
                ACCENT);
        TextView t =
                text(
                        f == 0
                                ? getString(R.string.t_no_mistakes)
                                : getResources().getQuantityString(R.plurals.t_mistakes, f, f),
                        18,
                        TEXT);
        t.setGravity(Gravity.CENTER);
        sheet.addView(t, fullWidth(dp(12)));
        TextView w;
        if (n != null) {
            sheet.addView(
                    centered(getString(R.string.t_up_next, label(n)), 16, MUTED),
                    fullWidth(dp(24)));
            w =
                    button(
                            getString(R.string.next),
                            true,
                            () -> {
                                course = n[0];
                                startStage(n[1], 0);
                            });
            sheet.addView(w, fullWidth(dp(8)));
        } else {
            w =
                    button(
                            getString(R.string.t_overview),
                            true,
                            () -> {
                                startActivity(
                                        new Intent(this, TrainingActivity.class)
                                                .addFlags(
                                                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                                                                | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                                finish();
                            });
            sheet.addView(w, fullWidth(dp(28)));
        }
        sheet.addView(
                button(getString(R.string.again), false, () -> startStage(training.stage, 0)),
                fullWidth(dp(12)));
        sheet.addView(button(getString(R.string.t_back), false, this::finish), fullWidth(dp(12)));
        w.requestFocus();
    }
}
