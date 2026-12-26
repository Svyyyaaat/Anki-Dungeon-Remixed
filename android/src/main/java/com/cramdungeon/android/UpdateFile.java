package com.cramdungeon.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.util.Log;

import com.shatteredpixel.shatteredpixeldungeon.services.updates.Versions;
import com.watabou.noosa.Game;

import java.io.File;
import java.io.FileNotFoundException;

/** Hands a downloaded update of the game to Android's installer, which asks the player and does the rest. */
public class UpdateFile extends ContentProvider {

    private static final String TAG = "CramDungeon";
    private static final String TYPE = "application/vnd.android.package-archive";

    public static File folder(Context context) {
        // the installer before Android 7 can only read files that everyone can
        File cache = Build.VERSION.SDK_INT >= 24 ? context.getCacheDir() : context.getExternalCacheDir();
        return new File(cache != null ? cache : context.getCacheDir(), "updates");
    }

    /** When the game starts: updates that are installed by now, or never got complete, only take up space. */
    public static void clean(Context context) {
        File[] files = folder(context).listFiles();
        if (files == null) return;
        for (File file : files) {
            String version = file.getName().substring(file.getName().lastIndexOf('-') + 1);
            if (version.endsWith(".part") || !Versions.isNewer(version, Game.version)) {
                file.delete();
            }
        }
    }

    public static boolean install(Activity activity, File file) {
        Uri uri = Build.VERSION.SDK_INT >= 24
                ? new Uri.Builder().scheme("content").authority(activity.getPackageName() + ".update")
                        .appendPath(file.getName()).build()
                : Uri.fromFile(file);
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, TYPE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "no installer took the update", e);
            return false;
        }
    }

    private File file(Uri uri) {
        // only the name counts, so nothing outside of the folder can be asked for
        return new File(folder(getContext()), new File(String.valueOf(uri.getLastPathSegment())).getName());
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        File file = file(uri);
        String[] columns = projection != null ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        Object[] row = new Object[columns.length];
        for (int i = 0; i < columns.length; i++) {
            row[i] = OpenableColumns.DISPLAY_NAME.equals(columns[i]) ? file.getName()
                    : OpenableColumns.SIZE.equals(columns[i]) ? (Object) file.length() : null;
        }
        MatrixCursor cursor = new MatrixCursor(columns, 1);
        cursor.addRow(row);
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return TYPE;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }
}
