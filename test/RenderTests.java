import io.github.maxkax.tetrazen.core.*;
import io.github.maxkax.tetrazen.render.*;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;

import javax.imageio.ImageIO;

/** Draws the board, messages and shapes without a phone. -Dimage=file.png saves the result. */
public class RenderTests extends TestBase {
    static final int B = 170, H = 330;

    static Settings defaults() {
        return Settings.loadFrom(
                new Store() {
                    public boolean flag(String n, boolean w) {
                        return w;
                    }

                    public int number(String n, int w) {
                        return w;
                    }

                    public String text(String n, String w) {
                        return w;
                    }
                });
    }

    static BoardRenderer renderer(Game s) {
        BoardRenderer f = new BoardRenderer();
        f.e = defaults();
        f.fontScale = 0.5f;
        f.set(s);
        return f;
    }

    /** Number of pixels that differ from an empty board. */
    static int litPixels(BufferedImage b, int x0, int y0) {
        int n = 0;
        for (int y = y0; y < y0 + H; y++)
            for (int x = x0; x < x0 + B; x++) {
                Color c = new Color(b.getRGB(x, y));
                if (c.getRed() + c.getGreen() + c.getBlue() > 240) n++;
            }
        return n;
    }

    static Settings withValues(Map<String, Object> m) {
        return Settings.loadFrom(
                new Store() {
                    public boolean flag(String n, boolean w) {
                        return (boolean) m.getOrDefault(n, w);
                    }

                    public int number(String n, int w) {
                        return (int) m.getOrDefault(n, w);
                    }

                    public String text(String n, String w) {
                        return w;
                    }
                });
    }

    static void sound() {
        Object[][] f = {
            {"SINGLE", 1, 1},
            {"DOUBLE", 2, 2},
            {"L-SPIN DOUBLE", 2, 2},
            {"TRIPLE", 3, 3},
            {"QUAD", 4, 4},
            {"T-SPIN SINGLE", 1, 4},
            {"MINI T-SPIN SINGLE", 1, 4},
            {"PERFECT CLEAR", 4, Sounds.PERFECT},
            {"T-SPIN", 0, Sounds.SILENT},
            {"MINI T-SPIN", 0, Sounds.SILENT},
            {"", 0, Sounds.SILENT}
        };
        for (Object[] x : f)
            is(x[2], Sounds.lineClear((String) x[0], (int) x[1]), "sound for " + x[0] + " " + x[1]);
        is(
                "70 100 15 1",
                defaults().music
                        + " "
                        + defaults().soundVolume
                        + " "
                        + defaults().softDrop
                        + " "
                        + defaults().botLevel,
                "default");
        is(40, withValues(Map.of("sounds", 40)).soundVolume, "saved volume");
        for (int i = 0; i < Sounds.VOLUME.length; i++) {
            isTrue(Sounds.isOn(defaults(), i), "on " + i);
            isTrue(!Sounds.isOn(withValues(Map.of("sounds", 0)), i), "off " + i);
        }
        isTrue(!Sounds.isOn(defaults(), Sounds.SILENT), "silent");
        isTrue(
                !Sounds.isOn(withValues(Map.of("pieceSounds", false)), Sounds.DROP),
                "drop sound off");
        int[][] k = {
            {-1, 0, 0}, {0, 0, 0}, {1, 0, 1}, {0, 2, 2}, {3, 2, 3}, {5, 0, 5}, {12, 0, 5}, {0, 9, 5}
        };
        for (int[] x : k)
            is(x[2], Sounds.stage(x[0], x[1]), "step at combo " + x[0] + " and B2B " + x[1]);
        is(
                "0.0 1.0 1.0",
                Sounds.level01(0) + " " + Sounds.level01(100) + " " + Sounds.level01(150),
                "level");
    }

    /**
     * The ending at five moments, won on top, lost below. The stack reaches above the top edge. See
     * it with -Dending=file.png.
     */
    static void ending() throws Exception {
        BufferedImage b = new BufferedImage(6 * B, 2 * H + 40, BufferedImage.TYPE_INT_RGB);
        SwingCanvas l = new SwingCanvas().on(b.createGraphics());
        int g = 14;
        int[][] h = new int[2][6];
        for (int i = 0; i < 2; i++) {
            Game s = new Game(Mode.MARATHON, new Options(), 5);
            for (int x = 0; x < 10; x++)
                for (int y = 0; y < 14 + x * 5 % 8; y++)
                    if ((x + 3 * y) % 11 != 0) s.board.set(x, y, 1 + (x / 2 + y / 3) % 7);
            BoardRenderer f = renderer(s);
            f.fontScale = 0.6f;
            int bottom = (i + 1) * (H + 15) - 5;
            f.draw(l, 10, bottom, g);
            h[i][0] = litPixels(b, 0, bottom - H + 5);
            isTrue(!f.hasEnding() && !f.endingDone(), "no ending yet");
            f.ending(i == 0, i == 0 ? "Finished!" : "Top out", 1000);
            f.skipEnding(false);
            isTrue(f.hasEnding() && !f.endingDone(), "last touch doesn't skip");
            long z = System.nanoTime();
            for (int n = 1; n < 6; n++) {
                while (System.nanoTime() - z < (n == 5 ? 1020 : n * 200) * 1000000L)
                    Thread.sleep(2);
                f.draw(l, n * B + 10, bottom, g);
                h[i][n] = litPixels(b, n * B, bottom - H + 5);
            }
            isTrue(f.endingDone(), "done");
            f.hideEnding();
            isTrue(!f.hasEnding(), "gone");
            f.motion = false;
            f.ending(i == 0, "", 1000);
            isTrue(f.endingDone(), "instant without animation");
            f.motion = true;
            f.ending(i == 0, "", 1000);
            f.skipEnding(true);
            isTrue(f.endingDone(), "skipped");
            f.set(s);
            isTrue(!f.hasEnding(), "new game");
        }
        isTrue(
                h[1][5] < h[1][0] / 5 && h[1][3] < h[1][0],
                "lost: pieces sink " + Arrays.toString(h[1]));
        isTrue(h[0][5] > h[0][0] / 3, "won: board stays " + Arrays.toString(h[0]));
        if (System.getProperty("ending") != null)
            ImageIO.write(b, "png", new File(System.getProperty("ending")));
    }

    static void render() throws Exception {
        List<Lesson.Course> courses = new ArrayList<>();
        for (String id : Files.readAllLines(Paths.get("app/assets/training/index.txt"))) {
            Lesson k = LessonTests.lesson(id);
            courses.addAll(k.courses);
            if (k.canMirror()) courses.addAll(k.mirror().courses);
        }
        int columns = 8;
        BufferedImage b =
                new BufferedImage(
                        columns * B,
                        (1 + (courses.size() + columns - 1) / columns) * H,
                        BufferedImage.TYPE_INT_RGB);
        Graphics2D g = b.createGraphics();
        SwingCanvas l = new SwingCanvas().on(g);
        Options o = new Options();
        String text = "Drag: move\nTap: rotate\nFlick down: drop\nHOLD: keep for later";
        // Guide: 5 seconds visible, then 2 seconds fading out
        int[] ms = {0, 4999, 5000, 6000, 6800, 7000}, on = new int[6];
        for (int i = 0; i < 6; i++) {
            BoardRenderer f = renderer(new Game(Mode.ZEN, o, 5));
            f.draw(l, i * B + 10, H - 10, 15);
            int empty = litPixels(b, i * B, 0);
            is(i < 5, f.drawGuide(l, text, ms[i]), "guide after " + ms[i] + " ms");
            on[i] = litPixels(b, i * B, 0) - empty;
        }
        isTrue(
                on[0] > 200
                        && on[0] == on[1]
                        && on[1] == on[2]
                        && on[3] < on[2]
                        && on[4] < on[3]
                        && on[5] == 0,
                "fades out " + Arrays.toString(on));
        for (int i = 6; i < 8; i++) {
            BoardRenderer f = renderer(new Game(Mode.ZEN, o, 5));
            f.e.effects = i == 6;
            f.draw(l, i * B + 10, H - 10, 15);
            int empty = litPixels(b, i * B, 0);
            f.levelUp("LEVEL 1234567");
            f.draw(l, i * B + 10, H - 10, 15);
            is(
                    i == 6,
                    litPixels(b, i * B, 0) > empty + 100,
                    "level on the board only with effects");
        }
        int n = 0;
        for (Lesson.Course k : courses) {
            Training t = new Training(k, 1, o);
            BoardRenderer f = renderer(t.game());
            f.training = t;
            f.fontScale = 1;
            int x = n % columns * B, y = (1 + n++ / columns) * H;
            f.drawShapes(l, x + 10, y + 10, x + B - 10, y + H - 10, 12);
            isTrue(litPixels(b, x, y) > 200, "shapes of " + k.title.in("de"));
        }
        if (System.getProperty("image") != null)
            ImageIO.write(b, "png", new File(System.getProperty("image")));
    }
}
