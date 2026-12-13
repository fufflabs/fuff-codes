package id.fuff.authenticator;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.*;

/** Test fixture only. Inputs and outputs are confined to the test APK's cache. */
public final class LocalFiles extends ContentProvider {
    static final Uri IMAGE = Uri.parse("content://id.fuff.tests.codes.files/image");
    static final Uri BACKUP = Uri.parse("content://id.fuff.tests.codes.files/backup");

    public boolean onCreate() {
        return true;
    }

    public String getType(Uri uri) {
        return IMAGE.equals(uri) ? "image/png" : "application/octet-stream";
    }

    public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
        return null;
    }

    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    public int delete(Uri uri, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }

    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }

    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!IMAGE.equals(uri) && !BACKUP.equals(uri)) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(
                new File(getContext().getCacheDir(), uri.getLastPathSegment()),
                ParcelFileDescriptor.parseMode(mode));
    }
}
