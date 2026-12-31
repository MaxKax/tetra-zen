package io.github.maxkax.tetrazen;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import io.github.maxkax.tetrazen.core.Replay;
import io.github.maxkax.tetrazen.core.Replays;

import java.io.FileNotFoundException;

/** Shares single replays, read only and only with the chosen app. */
public final class ReplayProvider extends ContentProvider {
    static Uri address(Context c, Replays.Item e) {
        return new Uri.Builder()
                .scheme("content")
                .authority(c.getPackageName() + ".replays")
                .appendPath(String.valueOf(e.id))
                .appendPath(Replays.fileName(e.header))
                .build();
    }

    private Replays.Item item(Uri u) throws FileNotFoundException {
        Replays.Item e = null;
        try {
            e = BaseActivity.replays(getContext()).find(Long.parseLong(u.getPathSegments().get(0)));
        } catch (RuntimeException x) { // handled below
        }
        if (e == null) throw new FileNotFoundException(u.toString());
        return e;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri u) {
        return Replay.MIME;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri u, String kind) throws FileNotFoundException {
        if (!kind.equals("r")) throw new SecurityException(kind);
        return ParcelFileDescriptor.open(item(u).file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri u, String[] columns, String where, String[] values, String order) {
        String[] s =
                columns == null
                        ? new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}
                        : columns;
        MatrixCursor c = new MatrixCursor(s);
        try {
            Replays.Item e = item(u);
            Object[] z = new Object[s.length];
            for (int i = 0; i < s.length; i++)
                z[i] =
                        s[i].equals(OpenableColumns.DISPLAY_NAME)
                                ? Replays.fileName(e.header)
                                : s[i].equals(OpenableColumns.SIZE) ? e.file.length() : null;
            c.addRow(z);
        } catch (FileNotFoundException e) { // empty
        }
        return c;
    }

    @Override
    public Uri insert(Uri u, ContentValues v) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri u, String where, String[] values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri u, ContentValues v, String where, String[] values) {
        throw new UnsupportedOperationException();
    }
}
