import io.github.maxkax.tetrazen.core.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public class ReplayTests extends TestBase {
    static void replay() {
        Mode[] m = {Mode.LINES40, Mode.BLITZ, Mode.MARATHON, Mode.VS};
        int good = 0;
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < 400; i++) {
            int rules = 1 + i / 4 % 3;
            Game s = round(m[i % 4], i * 7919L, i % 3 == 0 && m[i % 4] != Mode.VS, rules);
            if (s.end() == Game.RUNNING) {
                isTrue(false, "doesn't end");
                return;
            }
            Replay a = Replay.of(s, 1000L + i, false);
            if (a.mode == Mode.VS) {
                a = new Replay();
                a.mode = Mode.VS;
                a.names = new String[] {"A", "B"};
                Game z = round(Mode.VS, i, false, rules);
                a.add(new Game[] {s, z}, new InputLog[] {s.log(), z.log()});
            }
            String t = a.toText();
            Replay b = Replay.read(t);
            is(t, b.toText(), "text");
            b.check();
            texts.add(t);
            isTrue(t.contains("\"rules\": " + rules + ","), "rules");
            Replay header = Replay.readHeader(t.substring(0, Math.min(t.length(), 1200)));
            is(
                    a.mode + " " + a.score + " " + a.date + Arrays.toString(a.names),
                    header.mode
                            + " "
                            + header.score
                            + " "
                            + header.date
                            + Arrays.toString(header.names),
                    "header only");
            ReplayPlayer w = new ReplayPlayer(b.rounds.get(0));
            w.go(w.duration);
            if (w.game(0).checksum() == s.checksum()) good++;
            if (i % 10 != 0) continue;
            // Jumping gives the same state as running through
            Random r = new Random(i);
            ReplayPlayer v = new ReplayPlayer(b.rounds.get(0));
            for (int k = 0; k < 8; k++) {
                int z = r.nextInt(w.duration + 1);
                w.go(z);
                v.go(0);
                for (int q = 0; q < z; ) {
                    int d = Math.min(z - q, 1 + r.nextInt(400));
                    v.step(d);
                    q += d;
                }
                is(v.game(0).checksum(), w.game(0).checksum(), "jump");
            }
            w.go(0);
            int n = 0;
            while (!w.atEnd() && n < 5000) {
                int before = w.piece();
                w.nextPieceStep();
                if (!w.atEnd()) is(before + 1, w.piece(), "one piece forward");
                n++;
            }
            is(w.pieces(), w.piece(), "all pieces");
            while (w.time() > 0) {
                int before = w.piece();
                w.previousPieceStep();
                if (before > 1 && w.time() > 0)
                    isTrue(w.piece() == before - 1 || w.piece() == before, "back");
            }
            // Taking over: our own continuation is a valid replay again
            w.go(w.duration / 2);
            Game u = w.takeOverGame(0);
            u.setDirection(0);
            u.setSoftDrop(false);
            u.opt.softDrop = 40;
            u.optionsChanged();
            long previous = w.game(0).checksum();
            for (int k = 0; k < 4000 && u.end() == Game.RUNNING; k++) {
                u.action(r.nextInt(7));
                u.step(20);
            }
            is(previous, w.game(0).checksum(), "replay stays untouched");
            if (u.end() != Game.RUNNING) {
                if (u.mode == Mode.VS) continue;
                Replay f = Replay.of(u, 5, true);
                Replay.read(f.toText()).check();
                ok++;
            }
        }
        is(400, good, "replays equal");
        Game s = new Game(Mode.MARATHON, new Options(), 4L);
        Bot bot = new Bot(10, 4, Runnable::run);
        while (s.end() == Game.RUNNING) {
            bot.step(s);
            s.step(1);
        }
        is("1 150", s.end() + " " + Math.min(150, s.lineCount()), "bot finishes Marathon");
        Replay.read(Replay.of(s, 1, false).toText()).check();
        s.continueEndless();
        isTrue(s.endless(), "endless");
        for (int i = 0; i < 9000 && s.end() == Game.RUNNING; i++) {
            s.action(Game.HARD);
            s.step(200);
        }
        Replay.read(Replay.of(s, 1, false).toText()).check();
        ok++;
        Random r = new Random(3);
        int cases = 0, rejected = 0;
        for (String t : texts.subList(0, 60)) {
            for (int k : new int[] {0, 10, t.length() / 2, t.length() - 3}) {
                cases++;
                if (throwsError(() -> Replay.read(t.substring(0, k)).check())) rejected++;
            }
            String others =
                    t.replaceFirst(
                            "\"seed\": \"\\w+", "\"seed\": \"" + Long.toHexString(r.nextLong()));
            isTrue(!others.equals(t), "seed replaced");
            cases++;
            if (throwsError(() -> Replay.read(others).check())) rejected++;
        }
        is(cases, rejected, "broken replays rejected");
        String t = texts.get(0);
        isTrue(
                throwsError(
                        () ->
                                Replay.read(t.replaceFirst("\"score\": \\d+", "\"score\": 999999"))
                                        .check()),
                "faked score");
        try {
            Replay.read(t.replace("\"rules\": 1", "\"rules\": 9"));
            isTrue(false, "version");
        } catch (Replay.OtherVersion e) {
            ok++;
        }
        for (int i = 0; i < 3000; i++) {
            StringBuilder b = new StringBuilder(t);
            for (int k = 0; k < 3; k++)
                b.setCharAt(r.nextInt(b.length()), (char) (32 + r.nextInt(95)));
            try {
                Replay.read(b.toString()).check();
            } catch (IllegalArgumentException e) {
            }
        }
        ok++;
        json(texts);
        folder(texts);
        isTrue(new Game(new Options(), new Random(1)).log() == null, "Zen without replay");
        System.out.println(
                "40 Lines: "
                        + texts.get(0).length()
                        + " characters, Blitz: "
                        + texts.get(1).length());
    }

    /** Plays randomly to the end, with interruptions and changed settings. */
    static Game round(Mode m, long seed, boolean interrupt) {
        return round(m, seed, interrupt, Replay.RULES);
    }

    static Game round(Mode m, long seed, boolean interrupt, int rules) {
        Random r = new Random(seed);
        Options o = new Options();
        o.marathonLevel = 1 + r.nextInt(15);
        o.softDrop = r.nextInt(3) * 20;
        o.arr = r.nextInt(2) * 33;
        Game s = TestBench.game(m, o, seed, rules);
        for (int i = 0; i < 100000 && s.end() == Game.RUNNING; i++) {
            int a = r.nextInt(14);
            if (a < 7) s.action(a);
            else if (a == 7) s.setSoftDrop(r.nextBoolean());
            else if (a == 8) s.setDirection(r.nextInt(3) - 1);
            else if (a == 9 && r.nextInt(20) == 0) {
                o = s.opt;
                o.das = r.nextInt(300);
                o.softDrop = r.nextInt(3) * 20;
                o.pauseMs = r.nextInt(3) * 50;
                s.optionsChanged();
            } else if (a == 10 && m == Mode.VS && r.nextInt(6) == 0) s.receive(1 + r.nextInt(5));
            else if (a == 11 && interrupt && r.nextInt(8) == 0) {
                Options n = new Options();
                n.softDrop = 40;
                s = Game.fromText(m, s.toText(), n, new Random());
                s.optionsChanged();
            }
            s.step(r.nextInt(60));
        }
        return s;
    }

    /** Other programs may reorder, indent and add fields. */
    static void json(List<String> texts) {
        for (String t : texts.subList(0, 4)) {
            int r = t.indexOf(",\n\"rounds\":");
            String header = t.substring(2, r), rounds = t.substring(r + 2, t.lastIndexOf('}'));
            is(
                    t,
                    Replay.read(
                                    "{"
                                            + rounds
                                            + ", \"extra\": {\"a\": [1.5e3, null, \"\\u00e4\\n"
                                            + "\"]}, "
                                            + header
                                            + "}")
                            .toText(),
                    "other order");
            is(t, Replay.read(t.replace(",", " ,\r\n\t")).toText(), "whitespace");
            isTrue(throwsError(() -> Replay.read(t + "x")), "trailing text");
            isTrue(
                    throwsError(() -> Replay.read(t.replace("tetrazen-replay", "different"))),
                    "format");
            isTrue(
                    throwsError(
                            () -> Replay.read(t.replaceFirst("\"das\": \\d+", "\"das\": 99999"))),
                    "option");
        }
        for (String g :
                new String[] {
                    "[]", " {} ", "[1,-2,3.5,true,null,\"\\\"\"]", "{\"a\":{\"b\":[[]]}}"
                }) isTrue(TestBench.isJsonValid(g), g);
        for (String g :
                new String[] {
                    "",
                    "[",
                    "[1,]",
                    "{\"a\"}",
                    "{a:1}",
                    "[1 2]",
                    "tru",
                    "\"\\x\"",
                    "\"a",
                    "[1]]",
                    "[".repeat(100000),
                    "{\"a\":".repeat(50000)
                })
            isTrue(!TestBench.isJsonValid(g), "invalid " + g.substring(0, Math.min(9, g.length())));
        for (String g : new String[] {"Zoë \"x\" \\", "\uD83D\uDE00", "\uD83D", "a\nb\u0001"})
            is(g, TestBench.jsonText(g), "text");
    }

    static void folder(List<String> texts) {
        try {
            File o = Files.createTempDirectory("replays").toFile();
            String[] n = {"100.json", "101fb.json", "102i.json", "103.json"};
            for (int i = 0; i < 3; i++)
                Files.write(new File(o, n[i]).toPath(), texts.get(i).getBytes("UTF-8"));
            Files.write(
                    new File(o, n[3]).toPath(),
                    "{\"format\": \"tetrazen-replay\", broken".getBytes("UTF-8"));
            Replays r = new Replays(o);
            List<Replays.Item> l = r.list();
            is(3, l.size(), "broken file left out");
            for (int i = 0; i < 3; i++)
                is(texts.get(i), l.get(2 - i).loadFrom().toText(), "content");
            isTrue(
                    l.get(1).favorite()
                            && l.get(1).best()
                            && l.get(0).imported()
                            && !l.get(2).best(),
                    "marks");
            long id = r.importReplay(texts.get(3));
            isTrue(
                    r.find(id).imported() && r.find(id).file.getName().endsWith(".json"),
                    "imported");
            isTrue(Replays.fileName(l.get(0).header).endsWith(".json"), "file name");
            for (File f : o.listFiles()) f.delete();
            o.delete();
        } catch (IOException e) {
            isTrue(false, e.toString());
        }
    }
}
