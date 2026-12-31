import io.github.maxkax.tetrazen.core.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/**
 * Import from TETR.IO. The inputs in test/data were played by a script, Triangle.js calculated the
 * final board, pieces and lines. It doesn't count score, so that is 0.
 */
public class TetrioTests extends TestBase {
    static String file(String name) throws IOException {
        try (InputStream i = new GZIPInputStream(new FileInputStream("test/data/" + name))) {
            return new String(i.readAllBytes(), "UTF-8");
        }
    }

    static String reason(String t) {
        try {
            Tetrio.read(t).replay();
            return "works";
        } catch (Tetrio.Unsupported e) {
            return "" + e.reason;
        } catch (IllegalArgumentException e) {
            return "broken";
        }
    }

    static void tetrio() throws IOException {
        String solo = file("tetrio-40l.ttr.gz"), league = file("tetrio-league.ttrm.gz");
        isTrue(Tetrio.isRecognized(solo) && Tetrio.isRecognized(league), "recognized");
        Replay a = Tetrio.read(solo).replay(), b = Tetrio.read(league).replay();
        is("LINES40 1 13033 40", a.mode + " " + a.end + " " + a.time + " " + a.rows, "40 Lines");
        is(
                "VS 1 58 [1, 0] [alpha, beta]",
                b.mode
                        + " "
                        + b.end
                        + " "
                        + b.rows
                        + " "
                        + Arrays.toString(b.wins)
                        + " "
                        + Arrays.toString(b.names),
                "league");
        for (Replay x : new Replay[] {a, b}) {
            String t = x.toText();
            isTrue(
                    t.contains("\"version\": 3") && !Tetrio.isRecognized(t) && x.isFromTetrio(),
                    "own format");
            Replay y = Replay.read(t);
            is(t, y.toText(), "text");
            y.check();
            ok++;
        }
        // The file says 0, that is only a hint
        Tetrio p = Tetrio.read(solo);
        p.replay();
        isTrue(p.scoreDiffers, "score differs");
        p = Tetrio.read(solo.replace("\"score\":0", "\"score\":" + a.score));
        p.replay();
        isTrue(!p.scoreDiffers, "score equal");
        takeOver(a, b);
        // Blitz: time goes on normally after taking over
        Replay z =
                Tetrio.read(solo.replace("\"gamemode\":\"40l\"", "\"gamemode\":\"blitz\""))
                        .replay();
        is("BLITZ 2", z.mode + " " + z.end, "Blitz ended early");
        ReplayPlayer w = new ReplayPlayer(z.rounds.get(0));
        w.go(5000);
        Game s = w.takeOverGame(0);
        Bot bot = new Bot(7, 1, Runnable::run);
        while (s.end() == Game.RUNNING) {
            bot.step(s);
            s.step(1);
        }
        is("1 120000", s.end() + " " + s.time(), "Blitz to the end");
        Replay.read(Replay.of(s, 1, true).toText()).check();
        ok++;
        is(
                "QUICK_PLAY",
                reason(solo.replace("\"gamemode\":\"40l\"", "\"gamemode\":\"zenith\"")),
                "Quick Play");
        is(
                "RULES",
                reason(solo.replace("\"gamemode\":\"40l\"", "\"gamemode\":\"custom\"")),
                "unknown mode");
        is(
                "RULES",
                reason(solo.replace("\"handling\"", "\"boardwidth\":4,\"handling\"")),
                "other width");
        is("RULES", reason(league.replace("\"all-mini+\"", "\"handheld\"")), "unknown rule");
        is(
                "DEVIATION",
                reason(solo.replace("\"piecesplaced\":101", "\"piecesplaced\":95")),
                "other pieces");
        is(
                "DEVIATION",
                reason(solo.replaceFirst("\"key\":\"moveLeft\"", "\"key\":\"moveRight\"")),
                "other input");
        is("broken", reason(solo.substring(0, solo.length() / 2)), "half a file");
        isTrue(!Tetrio.isRecognized("{\"a\": 1}"), "foreign JSON");
        // Randomly damaged: reject or accept, but never crash
        Random r = new Random(5);
        String own = a.toText();
        for (int i = 0; i < 150; i++)
            for (String t : new String[] {solo, own}) {
                StringBuilder k = new StringBuilder(t);
                for (int n = 0; n < 3; n++)
                    k.setCharAt(r.nextInt(k.length()), (char) (32 + r.nextInt(95)));
                try {
                    if (t == solo) Tetrio.read(k.toString()).replay();
                    else Replay.read(k.toString()).check();
                } catch (IllegalArgumentException e) {
                }
            }
        ok++;
        folder(league);
    }

    static void takeOver(Replay a, Replay b) {
        Random r = new Random(7);
        for (int i = 0; i < 12; i++) {
            ReplayPlayer w = new ReplayPlayer(a.rounds.get(0));
            int t = i == 0 ? 0 : r.nextInt(w.duration - 1);
            w.go(t);
            Game v = w.game(0), s = w.takeOverGame(0);
            is(status(v), status(s), "same state");
            isTrue(s.end() == Game.RUNNING && s.time() == t, "keeps running");
            // The sequence stays the one from the original
            ReplayPlayer o = new ReplayPlayer(a.rounds.get(0));
            o.go(t);
            int n = s.placed();
            String sequence = "";
            for (int k = 0; k < 5; k++) sequence += s.next(k);
            if (s.hold() >= 0) {
                while (o.game(0).placed() < n + 1 && !o.atEnd()) o.nextPieceStep();
                if (o.game(0).placed() == n + 1 && o.game(0).hold() == s.hold())
                    is(sequence.charAt(0) + "", o.game(0).type() + "", "next piece");
            }
            s.setDirection(0);
            s.setSoftDrop(false);
            for (int k = 0; k < 3000 && s.end() == Game.RUNNING; k++) {
                s.action(r.nextInt(7));
                s.step(20);
            }
            Replay f = Replay.of(s, 5, true);
            Replay g = Replay.read(f.toText());
            g.check();
            // The continuation can be taken over again, before and after the seam
            for (int q : new int[] {t / 2, (t + s.time()) / 2}) {
                ReplayPlayer x = new ReplayPlayer(g.rounds.get(0));
                x.go(q);
                Game u = x.takeOverGame(0);
                for (int k = 0; k < 3000 && u.end() == Game.RUNNING; k++) {
                    u.action(r.nextInt(7));
                    u.step(20);
                }
                Replay.read(Replay.of(u, 5, true).toText()).check();
                ok++;
            }
        }
        for (int i = 0; i < 6; i++) {
            ReplayPlayer w = new ReplayPlayer(b.rounds.get(0));
            w.go(1500 * i + 700);
            int me = i % 2;
            Game s = w.takeOverGame(me);
            is(
                    status(w.game(me)) + w.game(me).attack().pending(),
                    status(s) + s.attack().pending(),
                    "state in VS");
            BotDuel d =
                    new BotDuel(
                            8,
                            s,
                            w.takeOverGame(1 - me),
                            new Options(),
                            new String[] {"a", "b"},
                            i,
                            Runnable::run);
            Bot bot = new Bot(9, i, Runnable::run);
            int k = 0;
            while (d.state() == Duel.RUNNING && k++ < 900000) {
                if (d.isOpen()) bot.step(d.game(0));
                d.advance(1);
            }
            isTrue(d.replay() != null, "match ends");
            Replay.read(d.replay().toText()).check();
            ok++;
        }
    }

    static String status(Game s) {
        StringBuilder t = new StringBuilder();
        for (int y = 0; y < Board.HEIGHT; y++)
            for (int x = 0; x < Board.WIDTH; x++) t.append(s.board.value(x, y));
        for (int i = 0; i < 6; i++) t.append(' ').append(s.next(i));
        return t
                + " "
                + s.type()
                + s.rotation()
                + " "
                + s.x()
                + " "
                + s.y()
                + " "
                + s.hold()
                + s.isHoldFree()
                + " "
                + s.score()
                + " "
                + s.lineCount()
                + " "
                + s.combo()
                + " "
                + s.b2bRun()
                + s.backToBack()
                + " "
                + s.placed();
    }

    static void folder(String league) throws IOException {
        File o = Files.createTempDirectory("tetrio").toFile();
        Replays r = new Replays(o);
        long index = r.importReplay(league);
        Replays.Item e = r.find(index);
        isTrue(e.imported() && e.loadFrom().isFromTetrio() && e.header.mode == Mode.VS, "saved");
        e.loadFrom().check();
        ok++;
        for (File f : o.listFiles()) f.delete();
        o.delete();
    }
}
