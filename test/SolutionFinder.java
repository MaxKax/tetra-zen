import io.github.maxkax.tetrazen.core.*;

import java.util.*;

/** Uses the real rotation rules to find paths to target cells and playable sequences. */
public class SolutionFinder {
    static Board boardOf(String[] r) {
        Board f = new Board();
        for (int i = 0; i < r.length; i++)
            for (int x = 0; x < 10; x++) if (r[i].charAt(x) != '.') f.set(x, r.length - 1 - i, 8);
        return f;
    }

    static boolean fillsRow(Board f, int[] z) {
        for (int i = 1; i < 8; i += 2) {
            boolean v = true;
            for (int x = 0; x < 10; x++) v &= f.value(x, z[i]) != 0;
            if (v) return true;
        }
        return false;
    }

    /** Which piece is reachable once some pieces of this phase are placed? */
    static final class PhasePlan {
        final Lesson.Phase p;
        final Board f;
        private final Map<Integer, Boolean> reachable = new HashMap<>();

        PhasePlan(Lesson.Phase p) {
            this.p = p;
            f =
                    boardOf(
                            Arrays.stream(p.target)
                                    .map(r -> r.replaceAll("[A-Z]", "."))
                                    .toArray(String[]::new));
        }

        boolean isReachable(int placed, int type, boolean lastOne) {
            return reachable.computeIfAbsent(
                    placed << 3 | type,
                    k -> {
                        boolean tspin = lastOne && p.clear.contains("T-SPIN");
                        if (tspin && type != Piece.T) return false;
                        place(placed, 1);
                        int[] target = p.placements(type);
                        boolean ok = PathFinder.pathTo(f, type, target, tspin) != null;
                        if (ok && !lastOne) {
                            place(1 << type, 1);
                            ok = !fillsRow(f, target);
                            place(1 << type, 0);
                        }
                        place(placed, 0);
                        return ok;
                    });
        }

        private void place(int amount, int value) {
            for (int t = 0; t < 7; t++)
                if ((amount >> t & 1) != 0) {
                    int[] z = p.placements(t);
                    for (int i = 0; i < 8; i += 2) f.set(z[i], z[i + 1], value);
                }
        }

        /**
         * Placing order ("H" = hold before the next piece) or null. Only the last piece may clear
         * rows.
         */
        String order(String sequence) {
            return order(sequence, (char) 0, 0, sequence.length());
        }

        private String order(String sequence, char hold, int placed, int remaining) {
            if (remaining == 0) return "";
            for (int use = 0; use < 2; use++) {
                String rest;
                char piece, h = hold;
                if (use == 0) {
                    if (sequence.isEmpty()) {
                        piece = hold;
                        h = 0;
                        rest = "";
                    } else {
                        piece = sequence.charAt(0);
                        rest = sequence.substring(1);
                    }
                } else {
                    if (sequence.isEmpty()) break;
                    h = sequence.charAt(0);
                    rest = sequence.substring(1);
                    if (hold == 0) {
                        if (rest.isEmpty()) break;
                        piece = rest.charAt(0);
                        rest = rest.substring(1);
                    } else piece = hold;
                }
                int type = Piece.NAMES.indexOf(piece);
                if (!isReachable(placed, type, remaining == 1)) continue;
                String w = order(rest, h, placed | 1 << type, remaining - 1);
                if (w != null) return (use == 1 ? "H" : "") + piece + w;
            }
            return null;
        }
    }

    static void sequences(String s, String rest, List<String> l) {
        if (rest.isEmpty()) {
            l.add(s);
            return;
        }
        for (int i = 0; i < rest.length(); i++)
            sequences(s + rest.charAt(i), rest.substring(0, i) + rest.substring(i + 1), l);
    }

    /**
     * Usage: SolutionFinder <target rows separated by |> <clear>. Prints how many sequences work,
     * with and without hold.
     */
    public static void main(String[] a) {
        for (int n = 0; n + 1 < a.length; n += 2) {
            Lesson.Phase p = new Lesson.Phase();
            p.target = a[n].split("\\|");
            p.clear = a[n + 1];
            String pieces = "";
            for (char c : Piece.NAMES.toCharArray()) if (a[n].indexOf(c) >= 0) pieces += c;
            PhasePlan plan = new PhasePlan(p);
            List<String> all = new ArrayList<>(),
                    without = new ArrayList<>(),
                    with = new ArrayList<>();
            sequences("", pieces, all);
            for (String s : all) {
                String w = plan.order(s);
                if (w != null) (w.contains("H") ? with : without).add(s);
            }
            Collections.shuffle(without, new Random(3));
            Collections.shuffle(with, new Random(3));
            System.out.println(
                    all.size()
                            + " sequences, without hold "
                            + without.size()
                            + " "
                            + without.subList(0, Math.min(8, without.size()))
                            + ", only with hold "
                            + with.size()
                            + " "
                            + with.subList(0, Math.min(8, with.size())));
        }
    }
}
