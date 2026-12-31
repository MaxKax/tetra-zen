package io.github.maxkax.tetrazen.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Replays saved in a folder. The file name holds a number and marks: f favorite, b best, i
 * imported. Without a mark only the newest ones are kept.
 */
public final class Replays {
    public static final int KEEP = 50;
    private final File folder;

    public Replays(File folder) {
        this.folder = folder;
        folder.mkdirs();
    }

    /** List item with the data from the file header. */
    public static final class Item {
        public final long id;
        public final Replay header;
        final String marks;
        public final File file;

        Item(long id, String marks, File file, Replay header) {
            this.id = id;
            this.marks = marks;
            this.file = file;
            this.header = header;
        }

        public boolean favorite() {
            return marks.contains("f");
        }

        public boolean best() {
            return marks.contains("b");
        }

        public boolean imported() {
            return marks.contains("i");
        }

        public Replay loadFrom() throws IOException {
            return Replay.read(text(new FileInputStream(file), Replay.MAX_CHARS));
        }
    }

    /** Reads max bytes at most, otherwise throws IOException. */
    public static String text(InputStream i, int max) throws IOException {
        try (InputStream e = i) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = e.read(b)) > 0; ) {
                if (o.size() + n > max) throw new IOException("too large");
                o.write(b, 0, n);
            }
            return new String(o.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /** Newest first, unreadable files are left out. */
    public List<Item> list() {
        List<Item> l = new ArrayList<>();
        String[] names = folder.list();
        if (names != null)
            for (String n : names) {
                Item e = item(n);
                if (e != null) l.add(e);
            }
        l.sort((a, b) -> Long.compare(b.id, a.id));
        return l;
    }

    private Item item(String name) {
        if (!name.matches("\\d{1,18}[fbi]*\\.json")) return null;
        int p = 0;
        while (Character.isDigit(name.charAt(p))) p++;
        File f = new File(folder, name);
        byte[] b = new byte[2000];
        try (InputStream i = new FileInputStream(f)) {
            int n = Math.max(0, i.read(b));
            return new Item(
                    Long.parseLong(name.substring(0, p)),
                    name.substring(p, name.indexOf('.')),
                    f,
                    Replay.readHeader(new String(b, 0, n, StandardCharsets.UTF_8)));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    public Item find(long id) {
        for (Item e : list()) if (e.id == id) return e;
        return null;
    }

    /** Returns the number, or -1 if saving failed. */
    public synchronized long store(Replay a, boolean best, boolean imported) {
        long id = System.currentTimeMillis();
        List<Item> l = list();
        if (!l.isEmpty() && l.get(0).id >= id) id = l.get(0).id + 1;
        File target =
                new File(folder, id + (best ? "b" : "") + (imported ? "i" : "") + Replay.EXTENSION);
        try {
            write(a.toText(), target);
        } catch (IOException e) {
            return -1;
        }
        cleanUp(a.mode);
        return id;
    }

    private static void write(String text, File target) throws IOException {
        File temp = new File(target.getPath() + ".new");
        try (FileOutputStream o = new FileOutputStream(temp)) {
            o.write(text.getBytes(StandardCharsets.UTF_8));
        }
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private void cleanUp(Mode m) {
        List<Item> best = new ArrayList<>();
        for (Item e : list()) if (e.best() && e.header.mode == m) best.add(e);
        best.sort(
                (a, b) ->
                        m == Mode.LINES40
                                ? Integer.compare(a.header.time, b.header.time)
                                : Long.compare(b.header.score, a.header.score));
        for (int i = HighScores.COUNT; i < best.size(); i++)
            marks(best.get(i), best.get(i).marks.replace("b", ""));
        int n = 0;
        for (Item e : list()) if (e.marks.isEmpty() && ++n > KEEP) e.file.delete();
    }

    private void marks(Item e, String marks) {
        e.file.renameTo(new File(folder, e.id + marks + Replay.EXTENSION));
    }

    public void favorite(Item e, boolean on) {
        marks(e, on ? e.favorite() ? e.marks : "f" + e.marks : e.marks.replace("f", ""));
    }

    public void delete(Item e) {
        e.file.delete();
    }

    /** The last import from TETR.IO matched in everything but the score. */
    public boolean scoreDiffers;

    /**
     * Checks and saves a replay from outside, also from TETR.IO. Throws IllegalArgumentException if
     * something is wrong.
     */
    public long importReplay(String text) {
        scoreDiffers = false;
        Replay a;
        if (Tetrio.isRecognized(text)) {
            Tetrio t = Tetrio.read(text);
            a = t.replay();
            scoreDiffers = t.scoreDiffers;
        } else a = Replay.read(text);
        a.check();
        return store(a, false, true);
    }

    public static String fileName(Replay a) {
        return "tetrazen-"
                + a.mode.name().toLowerCase(Locale.ROOT)
                + "-"
                + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date(a.date))
                + Replay.EXTENSION;
    }
}
