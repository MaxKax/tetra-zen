import io.github.maxkax.tetrazen.core.*;

public class TrainingTests extends LessonTests {
    static void training() throws Exception {
        hiddenPieces();
        Options o = new Options();
        o.pauseMs = 150;
        Lesson tki = lesson("tki"), dt = lesson("dtcannon"), ts = lesson("tspin");
        for (int st = 1; st <= 2; st++) {
            Game s = new Training(ts.courses.get(0), st, o).game();
            int y = s.y();
            s.step(1001);
            is(y - 1, s.y(), "falls one row per second");
            s.setSoftDrop(true);
            for (int i = 0; i < 3000 && s.groundFraction() == 0; i++) s.step(1);
            s.setSoftDrop(false);
            int ms = st == 1 ? 2000 : 500;
            s.step(ms - 20);
            is(0, s.placed(), "still free, stage " + st);
            s.step(40);
            is(1, s.placed(), "placed, stage " + st);
        }
        // Stage 1: the piece comes back at once, the board is as before
        Training t = new Training(tki.courses.get(0), 1, o);
        t.game().action(Game.HARD);
        is(Training.CORRECT, t.check(), "I is right");
        is(Training.NOTHING, t.check(), "only once");
        wait(t.game());
        String before = cells(t.game());
        is(Piece.O, t.game().type(), "O comes");
        t.game().action(Game.LEFT);
        t.game().action(Game.HARD);
        is(Training.WRONG, t.check(), "O wrong");
        is(
                "true 3 1 1",
                t.game().active()
                        + " "
                        + t.game().type()
                        + " "
                        + t.error()
                        + " "
                        + t.game().placed(),
                "O is back at once");
        is(before, cells(t.game()), "board as before");
        Rewind r = t.rewind();
        is(1, r.moveCount(), "one move back");
        isTrue(r.duration >= 1200 && r.duration <= 1700, "duration " + r.duration);
        int[] a = r.piece(0), z = r.piece(r.duration);
        is("3 2 0", a[0] + " " + a[2] + " " + a[3], "starts at the wrong place");
        is(
                "3 " + t.game().x() + " " + t.game().y(),
                z[0] + " " + z[2] + " " + z[3],
                "ends at the spawn position");
        for (int ms = 0, y = a[3]; ms <= r.duration; ms += 16) {
            int[] p = r.piece(ms);
            isTrue(p[3] >= y && p[3] <= y + 1, "smoothly upwards");
            y = p[3];
        }
        // Stage 2: a piece outside the shape comes back at once, the rest stays
        Lesson.Course flat = tki.courses.get(0);
        String ord;
        int e;
        t = new Training(flat, 2, o);
        isTrue(t.template() == null && !t.help(), "no marker");
        is("IZLSOJT", flat.phases.get(0).sequence(2), "second sequence");
        is("IOLSZJT", flat.phases.get(0).sequence(1), "first sequence");
        t.game().action(Game.HARD);
        is(Training.CORRECT, t.check(), "I is inside the shape");
        wait(t.game());
        before = cells(t.game());
        for (int i = 1; i <= 3; i++) {
            isTrue(!t.help(), "no help yet");
            is(Piece.Z, t.game().type(), "Z to move");
            t.game().action(Game.LEFT);
            t.game().action(Game.HARD);
            is(Training.WRONG, t.check(), "Z outside");
            is(
                    "1 1 " + i,
                    t.rewind().moveCount() + " " + t.game().placed() + " " + t.error(),
                    "only this move");
            is(before, cells(t.game()), "build stays");
        }
        isTrue(t.help() && t.template() == flat.phases.get(0), "template after 3 failed attempts");
        t = new Training(flat, 2, o);
        for (int i = 0; i < 3; i++) {
            t.game().action(Game.HARD);
            t.check();
            t.restartStage();
            if (i == 1) {
                t.restartStage();
                isTrue(!t.help(), "empty restart doesn't count");
            }
        }
        isTrue(t.help(), "restart counts as an attempt");
        for (int p = 0; p < 3; p++) {
            e = playPhase(t, plan(t));
            if (p < 2) {
                is(Training.PHASE_DONE, e, "goes on with help");
                t.next();
            } else is(Training.HELP_DONE, e, "doesn't count with help");
        }
        t.withoutHelp();
        isTrue(!t.help() && t.phase() == 0 && t.game().board.empty(), "again without help");
        // Last piece wasted: only that one comes back
        t = new Training(flat, 2, o);
        ord = plan(t);
        playPhase(t, ord.substring(0, ord.length() - 1));
        wait(t.game());
        before = cells(t.game());
        t.game().action(Game.HARD);
        is(Training.WRONG, t.check(), "T wasted");
        is(1, t.rewind().moveCount(), "only the T");
        is("6 " + Piece.T, t.game().placed() + " " + t.game().type(), "T again");
        is(before, cells(t.game()), "build stays");
        follow(
                t.game(),
                PathFinder.pathTo(
                        t.game().board, Piece.T, t.currentPhase().placements(Piece.T), true));
        is(Training.PHASE_DONE, t.check(), "second attempt works");
        // The same clear with another shape doesn't count: the S in phase two of the DT Cannon also
        // fits one column further left
        Lesson.Course k = dt.courses.get(0);
        int tried = 0;
        for (int st = 1; st <= 2; st++) {
            t = new Training(k, st, o);
            playPhase(t, plan(t));
            t.next();
            ord = plan(t);
            int s = ord.indexOf('S');
            if (s > 0 && ord.charAt(s - 1) == 'H') s--;
            playPhase(t, ord.substring(0, s));
            wait(t.game());
            if (ord.charAt(s) == 'H') {
                t.game().action(Game.HOLD);
                wait(t.game());
            }
            int[] fresh = t.currentPhase().placements(Piece.S).clone();
            for (int j = 0; j < 8; j += 2) fresh[j]--;
            if (PathFinder.pathTo(t.game().board, Piece.S, fresh, false) == null) continue;
            tried++;
            is(Training.WRONG, place(t, Piece.S, fresh), "other shape, stage " + st);
        }
        isTrue(tried > 0, "other shape tried");
        // Same shape, different split: the I is at the bottom instead of the top, covered by L and
        // J
        Lesson.Course second =
                Lesson.read(
                                "id: x\n"
                                        + "group: basics\n"
                                        + "course\n"
                                        + "phase\n"
                                        + "queue: ILJ\n"
                                        + "target\n"
                                        + "JIIIIL....\n"
                                        + "JJJLLL....\n"
                                        + "end\n")
                        .courses
                        .get(0);
        int[] bottom = {1, 0, 2, 0, 3, 0, 4, 0},
                left = {0, 0, 0, 1, 1, 1, 2, 1},
                right = {5, 0, 5, 1, 4, 1, 3, 1};
        t = new Training(second, 1, o);
        is(Training.WRONG, place(t, Piece.I, bottom), "stage 1 wants the marked place");
        t = new Training(second, 2, o);
        is(Training.CORRECT, place(t, Piece.I, bottom), "I at the bottom");
        is(Training.CORRECT, place(t, Piece.L, left), "L");
        is(Training.STAGE_DONE, place(t, Piece.J, right), "same shape counts");
        // If the build differs and the piece is wrong a second time, the phase restarts
        t = new Training(second, 2, o);
        place(t, Piece.I, bottom);
        for (int n = 1; n <= 2; n++) {
            wait(t.game());
            for (int m = 0; m < 9; m++) t.game().action(Game.RIGHT);
            t.game().action(Game.HARD);
            is(Training.WRONG, t.check(), "L outside");
            is(n == 1 ? 1 : 0, t.game().placed(), "after mistake " + n);
        }
        // Wrong clear: a triple is no double
        Lesson.Course wrong =
                Lesson.read(
                                "id: x\n"
                                        + "group: opener\n"
                                        + "course\n"
                                        + "phase\n"
                                        + "start\n"
                                        + "##........\n"
                                        + "#.........\n"
                                        + "#.########\n"
                                        + "#..#######\n"
                                        + "#.########\n"
                                        + "end\n"
                                        + "queue: T\n"
                                        + "target\n"
                                        + "##........\n"
                                        + "#.........\n"
                                        + "#T########\n"
                                        + "#TT#######\n"
                                        + "#T########\n"
                                        + "end\n"
                                        + "clear: T-SPIN DOUBLE\n")
                        .courses
                        .get(0);
        t = new Training(wrong, 2, o);
        follow(
                t.game(),
                PathFinder.pathTo(
                        t.game().board, Piece.T, new int[] {1, 0, 1, 1, 1, 2, 2, 1}, true));
        is(Training.WRONG, t.check(), "triple instead of double");
    }

    /**
     * The instructions in the Perfect Clear Opener word for word: rotate, shift, soft drop to the
     * ground, rotate.
     */
    static void hiddenPieces() throws Exception {
        int cw = Game.ROTATE_CW, ccw = Game.ROTATE_CCW;
        Lesson l = lesson("pco"), g = l.mirror();
        Object[][] f = {{l, 0, 1, ccw, 1, cw}, {g, 0, 1, cw, 0, ccw}};
        for (Object[] v : f)
            for (int stage = 1; stage < 3; stage++) {
                Training t =
                        new Training(
                                ((Lesson) v[0]).courses.get((Integer) v[1]), stage, new Options());
                t.begin((Integer) v[2]);
                Game s = t.game();
                wait(s);
                s.action((Integer) v[3]);
                for (int i = 0; i < (Integer) v[4]; i++) s.action(Game.RIGHT);
                s.setSoftDrop(true);
                while (s.y() != s.ghostY()) s.step(1);
                s.step(200);
                s.setSoftDrop(false);
                s.action((Integer) v[5]);
                s.action(Game.HARD);
                int e = t.check();
                isTrue(
                        e == Training.PHASE_DONE || e == Training.STAGE_DONE,
                        "guide " + t.course.title.in("en") + " phase " + v[2] + ": " + e);
            }
    }

    static String plan(Training t) {
        return new SolutionFinder.PhasePlan(t.currentPhase())
                .order(t.currentPhase().sequence(t.stage));
    }

    static int place(Training t, int type, int... placement) {
        wait(t.game());
        if (t.game().type() != type) return -2;
        int f = follow(t.game(), PathFinder.pathTo(t.game().board, type, placement, false));
        return f != 0 ? f : t.check();
    }

    static String cells(Game s) {
        StringBuilder b = new StringBuilder();
        for (int y = 0; y < 20; y++) for (int x = 0; x < 10; x++) b.append(s.board.value(x, y));
        return b.toString();
    }
}
