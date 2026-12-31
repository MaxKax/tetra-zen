import io.github.maxkax.tetrazen.core.*;

import java.nio.file.*;
import java.util.*;

/** Plays every phase of every lesson and checks the texts. */
public class LessonTests extends TestBase {
    static Lesson lesson(String id) throws Exception {
        return Lesson.read(Files.readString(Paths.get("app/assets/training/" + id + ".txt")));
    }

    static void lessons() throws Exception {
        Options o = new Options();
        o.pauseMs = 150;
        int number = 0;
        for (String id : Files.readAllLines(Paths.get("app/assets/training/index.txt"))) {
            Lesson l = lesson(id);
            is(id, l.id, "id");
            List<Lesson.Text> texts = new ArrayList<>();
            texts.add(l.title);
            for (Lesson.Section a : l.introduction) if (a.text != null) texts.add(a.text);
            for (Lesson.Course k : l.courses) {
                texts.add(k.title);
                for (Lesson.Phase p : k.phases) {
                    texts.add(p.text);
                    for (String t : p.text.byLanguage.values())
                        isTrue(t.length() <= 84, "too long for two lines: " + t);
                }
            }
            for (Lesson.Course k : l.courses)
                for (Lesson.Phase p : k.phases)
                    for (int st = 1; st <= 2; st++) {
                        int r = p.clearer(st);
                        boolean full = false;
                        for (String z : p.target) full |= z.indexOf('.') < 0;
                        is(full, r >= 0, "clearing piece " + id);
                        if (r < 0) continue;
                        boolean inside = false;
                        for (String z : p.target)
                            inside |= z.indexOf('.') < 0 && z.indexOf(Piece.NAMES.charAt(r)) >= 0;
                        isTrue(
                                inside && p.placements(r) != null,
                                "clearing piece in a full row " + id);
                        if (p.clear.contains("T-SPIN")) is(Piece.T, r, "T clears");
                    }
            for (String q : l.sources) isTrue(Lesson.page(q).matches("[a-z.]+"), "source " + q);
            for (Lesson.Text t : texts)
                for (String language : new String[] {"en", "de"})
                    isTrue(
                            t.byLanguage.containsKey(language),
                            id + ": text missing in " + language + " " + t.byLanguage);
            if (l.canMirror()) mirroring(l);
            is(l.group.equals("opener") ? 2 : 1, l.stageCount(), "stages " + id);
            List<String> stages = new ArrayList<>();
            for (int[] n = {0, 1}; n != null; n = l.nextStage(n[0], n[1]))
                stages.add(n[0] + "/" + n[1]);
            is(
                    l.courses.size() * l.stageCount(),
                    new HashSet<>(stages).size(),
                    "next leads through all stages " + id);
            is(l.courses.size() * l.stageCount(), stages.size(), "no stage twice " + id);
            for (Lesson x : l.canMirror() ? new Lesson[] {l, l.mirror()} : new Lesson[] {l})
                for (Lesson.Course k : x.courses)
                    for (int st = 1; st <= x.stageCount(); st++) {
                        Training t = new Training(k, st, o);
                        String where =
                                id
                                        + (x.mirrored ? " mirrored/" : "/")
                                        + k.title.in("en")
                                        + "/stage "
                                        + st;
                        for (int p = 0; p < k.phases.size(); p++, number++) {
                            Lesson.Phase ph = k.phases.get(p);
                            String ord = new SolutionFinder.PhasePlan(ph).order(ph.sequence(st));
                            boolean end = p + 1 == k.phases.size();
                            if (ord == null) {
                                isTrue(false, where + " phase " + (p + 1) + " not playable");
                                break;
                            }
                            is(
                                    end ? Training.STAGE_DONE : Training.PHASE_DONE,
                                    playPhase(t, ord),
                                    where + " phase " + (p + 1) + " " + ord);
                            if (!end) t.next();
                        }
                        is(0, t.error(), where + " failed");
                    }
        }
        System.out.println(number + " phases played");
    }

    /**
     * Texts that name sides or swapped pieces need their own version, and mirroring twice gives the
     * original.
     */
    static void mirroring(Lesson l) {
        Lesson g = l.mirror(), z = g.mirror();
        isTrue(g.mirrored && !z.mirrored && g.id.equals(l.id), "mirrored");
        for (int i = 0; i < l.courses.size(); i++) {
            Lesson.Course k = l.courses.get(i), m = g.courses.get(i);
            is(k.title.in("en"), m.name, "key stays");
            List<Lesson.Text> a = new ArrayList<>(Arrays.asList(k.title)),
                    b = new ArrayList<>(Arrays.asList(m.title));
            for (int p = 0; p < k.phases.size(); p++) {
                Lesson.Phase v = k.phases.get(p),
                        w = m.phases.get(p),
                        u = z.courses.get(i).phases.get(p);
                a.add(v.text);
                b.add(w.text);
                is(
                        String.join("|", v.target) + v.sequences + String.join("|", v.start),
                        String.join("|", u.target) + u.sequences + String.join("|", u.start),
                        "mirrored twice");
                for (int r = 0; r < v.target.length; r++)
                    for (int x = 0; x < 10; x++)
                        is(
                                (int)
                                        "JLZS.#IOT"
                                                .charAt("LJSZ.#IOT".indexOf(v.target[r].charAt(x))),
                                (int) w.target[r].charAt(9 - x),
                                "side swapped");
            }
            for (int t = 0; t < a.size(); t++)
                for (String language : new String[] {"en", "de"}) {
                    String s = a.get(t).in(language);
                    if (s.matches(
                                    "(?iU).*\\b(left|right|links|rechts|linke[nrs]?|rechte[nrs]?|column|spalte)\\b.*")
                            || s.matches("(?U).*\\b[LJSZ]\\b.*"))
                        isTrue(
                                a.get(t).mirrored.containsKey(language)
                                        && !b.get(t).in(language).equals(s),
                                l.id + ": mirrored." + language + " missing for: " + s);
                    isTrue(
                            b.get(t).in(language).length() <= 84
                                    && !b.get(t).in(language).isEmpty(),
                            "text " + b.get(t).in(language));
                }
        }
    }

    static void wait(Game s) {
        for (int w = 0; w < 400 && !s.active(); w++) s.step(1);
    }

    /** Follows a stages and drops the piece. 0 = worked. */
    static int follow(Game s, List<Integer> w) {
        if (w == null) return -3;
        for (int a : w) {
            if (a >= 0) {
                if (!s.action(a)) return -4;
                continue;
            }
            int y = s.y();
            s.setSoftDrop(true);
            for (int k = 0; k < 300 && s.y() == y && s.active(); k++) s.step(1);
            s.setSoftDrop(false);
            if (s.y() != y - 1) return -5;
        }
        s.action(Game.HARD);
        return 0;
    }

    /** Plays a phase following a plan of the SolutionFinder. */
    static int playPhase(Training t, String order) {
        int e = Training.NOTHING, placed = 0;
        for (int i = 0; i < order.length(); i++) {
            Game s = t.game();
            wait(s);
            if (order.charAt(i) == 'H') {
                if (!s.action(Game.HOLD)) return -1;
                i++;
            }
            int type = Piece.NAMES.indexOf(order.charAt(i));
            if (s.type() != type) return -2;
            Lesson.Phase ph = t.currentPhase();
            boolean last = ++placed == ph.sequence(t.stage).length();
            int f =
                    follow(
                            s,
                            PathFinder.pathTo(
                                    s.board,
                                    type,
                                    ph.placements(type),
                                    last && ph.clear.contains("T-SPIN")));
            if (f != 0) return f;
            e = t.check();
            if (e == Training.WRONG) return -6;
        }
        return e;
    }
}
