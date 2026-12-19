package com.shuvarek.cube3d;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Persists face photos in app-private storage (filesDir) so they survive
 * restarts and are shared between the main activity and the screen saver
 * (Daydream), which runs as a separate renderer instance.
 */
public final class FaceStorage {

    private static final String FILE_PREFIX = "face_";
    private static final String FILE_SUFFIX = ".jpg";
    private static final int TARGET_SIZE = 1024;
    private static final int JPEG_QUALITY = 90;

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    private FaceStorage() {
    }

    /** Saves the photo asynchronously; failures are silently ignored. */
    public static void saveFaceAsync(Context context, int face, Bitmap bitmap) {
        IO.execute(() -> {
            try (FileOutputStream out = new FileOutputStream(fileFor(context, face))) {
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out);
            } catch (Exception e) {
                // Keep going — the photo simply won't persist.
            }
        });
    }

    /** Returns null when no photo was saved for this face. */
    public static Bitmap loadFace(Context context, int face) {
        File file = fileFor(context, face);
        if (!file.exists()) {
            return null;
        }
        String path = file.getAbsolutePath();
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = computeInSampleSize(bounds, TARGET_SIZE);
        return BitmapFactory.decodeFile(path, options);
    }

    private static File fileFor(Context context, int face) {
        return new File(context.getFilesDir(), FILE_PREFIX + face + FILE_SUFFIX);
    }

    private static int computeInSampleSize(BitmapFactory.Options bounds, int targetSize) {
        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= targetSize
                && bounds.outHeight / (sample * 2) >= targetSize) {
            sample *= 2;
        }
        return sample;
    }
}
