package com.shuvarek.cube3d;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class MainActivity extends Activity {

    private static final String TAG = "MainActivity";
    private static final int REQUEST_PICK_IMAGE = 42;
    private static final int TARGET_TEXTURE_SIZE = 512;

    private GLSurfaceView glSurfaceView;
    private SphereRenderer renderer;
    private float lastTouchX;
    private float lastTouchY;
    private int pendingFace = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        renderer = new SphereRenderer();
        loadSavedFaces();
        glSurfaceView = new GLSurfaceView(this);
        glSurfaceView.setEGLContextClientVersion(1);
        // Keep the GL context (textures!) alive while the photo picker is on top.
        glSurfaceView.setPreserveEGLContextOnPause(true);
        glSurfaceView.setRenderer(renderer);
        glSurfaceView.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getX() - lastTouchX;
                    float dy = event.getY() - lastTouchY;
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    renderer.onTouchDrag(dx, dy);
                    return true;
                default:
                    return false;
            }
        });

        Button addPhotoButton = new Button(this);
        addPhotoButton.setText(R.string.add_photo);
        addPhotoButton.setOnClickListener(v -> showFacePicker());

        Button animationButton = new Button(this);
        animationButton.setText(R.string.animate);
        animationButton.setOnClickListener(v -> {
            boolean enable = !renderer.isAnimationEnabled();
            renderer.setAnimationEnabled(enable);
            animationButton.setText(enable ? R.string.stop_animation : R.string.animate);
        });

        Button dreamButton = new Button(this);
        dreamButton.setText(R.string.dream_settings);
        dreamButton.setOnClickListener(v -> openDreamSettings());

        int margin = (int) (24 * getResources().getDisplayMetrics().density);
        LinearLayout buttonBar = new LinearLayout(this);
        buttonBar.setOrientation(LinearLayout.HORIZONTAL);
        buttonBar.setGravity(Gravity.CENTER);
        int sideMargin = margin / 2;
        LinearLayout.LayoutParams photoParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        photoParams.setMargins(sideMargin, 0, sideMargin, 0);
        buttonBar.addView(addPhotoButton, photoParams);
        LinearLayout.LayoutParams animParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        animParams.setMargins(sideMargin, 0, sideMargin, 0);
        buttonBar.addView(animationButton, animParams);
        LinearLayout.LayoutParams dreamParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        dreamParams.setMargins(sideMargin, 0, sideMargin, 0);
        buttonBar.addView(dreamButton, dreamParams);

        final FrameLayout.LayoutParams buttonParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        buttonParams.setMargins(margin, margin, margin, margin);

        FrameLayout root = new FrameLayout(this);
        root.addView(glSurfaceView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(buttonBar, buttonParams);
        // With edge-to-edge enforced (targetSdk 35+), content is drawn under the
        // system bars — lift the buttons above the navigation bar.
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            buttonParams.setMargins(margin, margin, margin,
                    margin + insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(root);
    }

    /** Opens the system screen saver (Daydream) settings, where "Kulka 3D" is listed. */
    private void openDreamSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
        } catch (Exception e) {
            Log.w(TAG, "Dream settings screen not available on this device", e);
            Toast.makeText(this, R.string.dream_settings_unavailable,
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void showFacePicker() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.choose_face)
                .setItems(R.array.face_names, (dialog, which) -> {
                    pendingFace = which;
                    launchImagePicker();
                })
                .show();
    }

    private void launchImagePicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        startActivityForResult(
                Intent.createChooser(intent, getString(R.string.pick_image)),
                REQUEST_PICK_IMAGE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_PICK_IMAGE) {
            return;
        }
        int face = pendingFace;
        pendingFace = -1;
        if (resultCode != RESULT_OK || data == null || data.getData() == null || face < 0) {
            return;
        }
        Bitmap bitmap = decodeScaled(data.getData());
        if (bitmap != null) {
            renderer.setFaceTexture(face, bitmap);
            FaceStorage.saveFaceAsync(this, face, bitmap);
        }
    }

    /** Restores photos persisted by earlier sessions (also used by the dream). */
    private void loadSavedFaces() {
        for (int face = 0; face < 6; face++) {
            Bitmap saved = FaceStorage.loadFace(this, face);
            if (saved != null) {
                renderer.setFaceTexture(face, saved);
            }
        }
    }

    /** Decodes the picked image downscaled so its shorter side is around the texture size. */
    private Bitmap decodeScaled(Uri uri) {
        try {
            byte[] bytes = readAll(getContentResolver().openInputStream(uri));
            if (bytes == null) {
                return null;
            }

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);

            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = computeInSampleSize(bounds, TARGET_TEXTURE_SIZE * 2);
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            if (bitmap == null) {
                return null;
            }
            return applyExifRotation(bytes, bitmap);
        } catch (Exception e) {
            Log.e(TAG, "Failed to decode picked image", e);
            return null;
        }
    }

    private static int computeInSampleSize(BitmapFactory.Options bounds, int targetSize) {
        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= targetSize
                && bounds.outHeight / (sample * 2) >= targetSize) {
            sample *= 2;
        }
        return sample;
    }

    private Bitmap applyExifRotation(byte[] bytes, Bitmap bitmap) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return bitmap;
        }
        try {
            ExifInterface exif = new ExifInterface(new ByteArrayInputStream(bytes));
            int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            int degrees;
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    degrees = 90;
                    break;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    degrees = 180;
                    break;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    degrees = 270;
                    break;
                default:
                    return bitmap;
            }
            Matrix matrix = new Matrix();
            matrix.postRotate(degrees);
            Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0,
                    bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            if (rotated != bitmap) {
                bitmap.recycle();
            }
            return rotated;
        } catch (Exception e) {
            Log.w(TAG, "Could not read EXIF orientation", e);
            return bitmap;
        }
    }

    private static byte[] readAll(InputStream input) {
        if (input == null) {
            return null;
        }
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        } catch (Exception e) {
            Log.e(TAG, "Failed to read image data", e);
            return null;
        } finally {
            try {
                input.close();
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        glSurfaceView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        glSurfaceView.onResume();
    }
}
