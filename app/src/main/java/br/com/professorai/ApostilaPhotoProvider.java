package br.com.professorai;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Serves temporary camera capture files created in cacheDir/apostila_captures
 * without requiring legacy storage permissions or external AndroidX FileProvider.
 */
public final class ApostilaPhotoProvider extends ContentProvider {
    static final String AUTHORITY = "br.com.professorai.apostilaphotos";
    static final String DIR_NAME = "apostila_captures";

    @Override
    public boolean onCreate() {
        return true;
    }

    static Uri contentUriForFileName(String fileName) {
        return new Uri.Builder()
            .scheme("content")
            .authority(AUTHORITY)
            .appendPath(fileName)
            .build();
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (getContext() == null || uri == null) {
            throw new FileNotFoundException("Contexto ou URI inválido.");
        }
        String fileName = uri.getLastPathSegment();
        if (fileName == null || !fileName.matches("^[a-zA-Z0-9._-]+$")) {
            throw new FileNotFoundException("Nome de arquivo de foto inválido.");
        }
        File dir = new File(getContext().getCacheDir(), DIR_NAME);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new FileNotFoundException("Não foi possível preparar pasta temporária.");
        }
        File target = new File(dir, fileName);
        int accessMode = ParcelFileDescriptor.MODE_READ_WRITE;
        if (mode != null && "r".equals(mode)) {
            accessMode = ParcelFileDescriptor.MODE_READ_ONLY;
        } else if (mode != null && mode.contains("w")) {
            accessMode = ParcelFileDescriptor.MODE_CREATE
                | ParcelFileDescriptor.MODE_READ_WRITE
                | ParcelFileDescriptor.MODE_TRUNCATE;
        }
        return ParcelFileDescriptor.open(target, accessMode);
    }

    @Override
    public String getType(Uri uri) {
        return "image/jpeg";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
