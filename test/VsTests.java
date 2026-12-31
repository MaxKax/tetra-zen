import io.github.maxkax.tetrazen.core.*;

import java.util.*;

public class VsTests extends TestBase {
    static void vs() {
        // {lines, spin, chain, combo, result}
        int[][] k = {
            {1, 0, 0, 0, 0},
            {2, 0, 0, 0, 1},
            {3, 0, 0, 0, 2},
            {4, 0, 0, 0, 4},
            {4, 0, 1, 0, 5},
            {1, 1, 0, 0, 0},
            {1, 1, 1, 0, 1},
            {2, 1, 0, 0, 1},
            {1, 2, 0, 0, 2},
            {2, 2, 0, 0, 4},
            {3, 2, 0, 0, 6},
            {3, 2, 1, 0, 7},
            {2, 0, 0, 1, 1},
            {2, 0, 0, 2, 1},
            {2, 0, 0, 4, 2},
            {4, 0, 0, 1, 5},
            {4, 0, 0, 4, 8},
            {2, 2, 1, 2, 7},
            {1, 0, 0, 1, 0},
            {1, 0, 0, 2, 1},
            {1, 0, 0, 5, 1},
            {1, 0, 0, 6, 2},
            {1, 0, 0, 16, 3}
        };
        for (int[] z : k)
            is(
                    z[4],
                    TestBench.strength(z[0], z[1], z[2] == 1, z[3]),
                    "attack " + Arrays.toString(z));
        // Chain: the second difficult clear adds 1, surge from 4 on, sent in three parts when it
        // breaks
        TestBench p = new TestBench();
        is("[4]", p.clearRows(4, 0), "Quad");
        is(0, p.a.chain(), "chain 0");
        is("[5]", p.clearRows(4, 0), "chain 1");
        p.clearRows(4, 0);
        p.clearRows(4, 0);
        is(0, p.a.surge(), "no surge yet");
        p.clearRows(4, 0);
        is(4, p.a.surge(), "surge 4");
        p.clearRows(2, 2);
        is(5, p.a.surge(), "surge 5");
        is("[2, 2, 1]", p.clearRows(1, 0), "chain breaks");
        is(0, p.a.surge(), "empty");
        is(0, p.a.chain(), "chain gone");
        p = new TestBench();
        for (int i = 0; i < 9; i++) p.clearRows(4, 0);
        is(8, p.a.surge(), "surge 8");
        is("[3, 3, 2, 1]", p.clearRows(2, 0), "8 in three parts");
        p = new TestBench();
        p.clearRows(4, 0);
        is("[5, 5]", TestBench.text(p.perfect(4)), "Perfect Clear");
        p = new TestBench();
        p.placed = 20;
        p.receiveAttack(3);
        is("[1]", p.clearRows(4, 0), "rest after cancelling");
        is(0, p.a.pending(), "cancelled");
        p.receiveAttack(6);
        is("[]", p.clearRows(4, 0), "all cancelled");
        is(1, p.a.pending(), "rest is pending");
        p = new TestBench();
        p.placed = 5;
        p.receiveAttack(6);
        is("[2]", p.clearRows(4, 0), "doubled at the start");
        is(0, p.a.pending(), "cancelled twice as much");
        Game s = boardOf("OOOOOOO");
        s.receive(5);
        s.receive(6);
        s.action(Game.HARD);
        is(11, s.attack().pending(), "still travelling");
        s.step(400);
        s.action(Game.HARD);
        is(3, s.attack().pending(), "8 at most");
        int gray = 0;
        Set<Integer> holes = new TreeSet<>();
        int variant = 0, before = -1;
        for (int y = 0; y < 8; y++) {
            int l = -1, n = 0;
            for (int x = 0; x < 10; x++)
                if (s.board.value(x, y) == 0) l = x;
                else if (s.board.value(x, y) == 8) n++;
            if (n == 9) gray++;
            if (before >= 0 && l != before) variant++;
            before = l;
        }
        is(8, gray, "8 gray rows");
        is(1, variant, "one hole per attack");
        isTrue(s.board.value(4, 8) != 0, "pieces above");
        s.action(Game.HARD);
        is(0, s.attack().pending(), "rest comes afterwards");
        // A clear holds back garbage
        s = boardOf("IIIIIII", "####......");
        s.receive(4);
        s.step(400);
        s.action(Game.RIGHT);
        s.action(Game.HARD);
        s.step(1);
        int four = s.attack().pending();
        is(0, four, "they come without a clear");
        s = boardOf("IOIIIII", "######....");
        s.receive(4);
        s.step(400);
        for (int i = 0; i < 3; i++) s.action(Game.RIGHT);
        s.action(Game.HARD);
        is(
                "0 1 true",
                s.attack().pending() + " " + s.lastRows() + " " + s.board.empty(),
                "perfect clear cancels");
        // All-spin: S gets stuck below the overhang
        s = boardOf("SOOOOOO", "##..######", "#..#######");
        final String[] t = {""};
        s.setListener(
                new Game.Listener() {
                    public void pieceGone() {}

                    public void hardDrop(int a, int b, int c, int d, int e) {}

                    public void scored(int[] r, String a, String b, int c) {
                        t[0] = a;
                    }

                    public void boardFull() {}
                });
        s.action(Game.LEFT);
        s.action(Game.LEFT);
        s.action(Game.HARD);
        isTrue(!t[0].contains("SPIN"), "no spin without a rotation: " + t[0]);
        // Losing: high stack
        s = boardOf("OOOOOOO");
        for (int i = 0; i < 40 && s.end() == Game.RUNNING; i++) {
            s.receive(8);
            s.step(340);
            s.action(Game.HARD);
        }
        is(Game.FULL, s.end(), "board full");
        // The speed goes up after two minutes
        isTrue(
                TestBench.speed(0) == TestBench.speed(119000)
                        && TestBench.speed(180000) > TestBench.speed(0) * 5,
                "speed");
        // Same pieces for both, match to 2 wins, replay of it
        BotDuel d = new BotDuel(9, 2, new Options(), "Me", "Bot|9", 77, Runnable::run);
        for (int i = 0; i < 5; i++) is(d.game(0).next(i), d.game(1).next(i), "same pieces");
        isTrue(!d.isOpen(), "Countdown");
        for (int i = 0; i < 2000000 && d.state() != Duel.MATCH_OVER; i++) {
            if (d.isOpen() && d.game(0).time() % 900 == 0) d.game(0).action(Game.HARD);
            d.advance(1);
        }
        is(2, d.wins[1], "bot wins");
        Replay a = Replay.read(d.replay().toText());
        a.check();
        is(2, a.rounds.size(), "two rounds");
        is("Bot9", a.names[1], "name without special characters");
        // Takeover: the bot continues for the opponent
        ReplayPlayer w = new ReplayPlayer(a.rounds.get(0));
        w.go(w.duration / 2);
        BotDuel u =
                new BotDuel(
                        10,
                        w.takeOverGame(0),
                        w.takeOverGame(1),
                        new Options(),
                        a.names,
                        5,
                        Runnable::run);
        int g = u.game(1).placed();
        for (int i = 0; i < 600000 && u.state() == Duel.RUNNING; i++) {
            u.advance(1);
        }
        is(Duel.MATCH_OVER, u.state(), "takeover ends");
        isTrue(u.game(1).placed() > g, "bot keeps placing");
        Replay.read(u.replay().toText()).check();
        isTrue(u.replay().continued, "mark");
    }

    /** VS game with a given board, rows from top to bottom. */
    static Game boardOf(String sequence, String... r) {
        Game s = new Game(Mode.VS, new Options(), 1);
        String[] t = s.toText().split("#")[0].split(";");
        s = Game.fromText(Mode.VS, set(t, sequence), new Options(), new Random(1));
        Game n = s;
        for (int i = 0; i < r.length; i++)
            for (int x = 0; x < 10; x++)
                n.board.set(x, r.length - 1 - i, r[i].charAt(x) == '.' ? 0 : 8);
        return n;
    }
}
