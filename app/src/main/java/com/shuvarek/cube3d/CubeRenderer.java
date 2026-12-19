package com.shuvarek.cube3d;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

import android.graphics.Bitmap;
import android.opengl.GLSurfaceView;
import android.opengl.GLU;
import android.opengl.GLUtils;
import android.opengl.Matrix;

public class CubeRenderer implements GLSurfaceView.Renderer {

    private static final float TOUCH_SCALE_FACTOR = 0.35f;
    private static final float VIEW_EXTENT = 1.2f;
    private static final float EYE_Z = 5f;
    private static final int MATRIX_SIZE = 16;
    private static final int TEXTURE_SIZE = 512;

    private final Cube cube = new Cube();

    /** Accumulated rotation, column-major 4x4, in world (screen) axes. */
    private final float[] rotation = new float[MATRIX_SIZE];
    private final float[] delta = new float[MATRIX_SIZE];
    private final float[] product = new float[MATRIX_SIZE];
    private final float[] renderMatrix = new float[MATRIX_SIZE];

    private final int[] textureIds = new int[Cube.FACE_COUNT];
    private final boolean[] faceTextured = new boolean[Cube.FACE_COUNT];
    /** Source bitmaps kept alive so textures can be re-uploaded after an EGL context loss. */
    private final Bitmap[] faceBitmaps = new Bitmap[Cube.FACE_COUNT];
    private final boolean[] needsUpload = new boolean[Cube.FACE_COUNT];
    private boolean texturesGenerated;

    public CubeRenderer() {
        Matrix.setIdentityM(rotation, 0);
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        gl.glDisable(GL10.GL_DITHER);
        gl.glEnable(GL10.GL_DEPTH_TEST);
        gl.glDepthFunc(GL10.GL_LEQUAL);
        gl.glEnable(GL10.GL_CULL_FACE);
        gl.glShadeModel(GL10.GL_SMOOTH);
        gl.glClearColor(0.08f, 0.08f, 0.12f, 1f);
        // Texture contents do not survive an EGL context change;
        // re-upload every retained photo on the next frames.
        texturesGenerated = false;
        java.util.Arrays.fill(faceTextured, false);
        java.util.Arrays.fill(needsUpload, true);
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        gl.glViewport(0, 0, width, height);
        float ratio = (float) width / height;
        gl.glMatrixMode(GL10.GL_PROJECTION);
        gl.glLoadIdentity();
        if (width >= height) {
            gl.glFrustumf(-VIEW_EXTENT * ratio, VIEW_EXTENT * ratio,
                    -VIEW_EXTENT, VIEW_EXTENT, 3f, 7f);
        } else {
            gl.glFrustumf(-VIEW_EXTENT, VIEW_EXTENT,
                    -VIEW_EXTENT / ratio, VIEW_EXTENT / ratio, 3f, 7f);
        }
    }

    /**
     * Applies a drag as a rotation around fixed screen axes (trackball style):
     * horizontal drag spins around the world Y axis, vertical drag around the
     * world X axis, regardless of the cube's current orientation.
     */
    public void onTouchDrag(float dx, float dy) {
        synchronized (this) {
            if (dx != 0f) {
                Matrix.setRotateM(delta, 0, dx * TOUCH_SCALE_FACTOR, 0f, 1f, 0f);
                Matrix.multiplyMM(product, 0, delta, 0, rotation, 0);
                System.arraycopy(product, 0, rotation, 0, MATRIX_SIZE);
            }
            if (dy != 0f) {
                Matrix.setRotateM(delta, 0, dy * TOUCH_SCALE_FACTOR, 1f, 0f, 0f);
                Matrix.multiplyMM(product, 0, delta, 0, rotation, 0);
                System.arraycopy(product, 0, rotation, 0, MATRIX_SIZE);
            }
        }
    }

    /**
     * Sets a photo on a face. Safe to call from any thread; the actual upload
     * happens on the GL thread during the next frame.
     */
    public void setFaceTexture(int face, Bitmap bitmap) {
        if (face < 0 || face >= Cube.FACE_COUNT || bitmap == null || bitmap.isRecycled()) {
            return;
        }
        synchronized (this) {
            Bitmap previous = faceBitmaps[face];
            faceBitmaps[face] = bitmap;
            needsUpload[face] = true;
            if (previous != null) {
                previous.recycle();
            }
        }
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        gl.glClear(GL10.GL_COLOR_BUFFER_BIT | GL10.GL_DEPTH_BUFFER_BIT);

        applyPendingTextures(gl);

        gl.glMatrixMode(GL10.GL_MODELVIEW);
        gl.glLoadIdentity();
        GLU.gluLookAt(gl, 0f, 0f, EYE_Z, 0f, 0f, 0f, 0f, 1f, 0f);
        synchronized (this) {
            System.arraycopy(rotation, 0, renderMatrix, 0, MATRIX_SIZE);
        }
        gl.glMultMatrixf(renderMatrix, 0);

        cube.bind(gl);
        for (int face = 0; face < Cube.FACE_COUNT; face++) {
            if (faceTextured[face]) {
                // Neutral color so the photo is not tinted by the face color.
                gl.glDisableClientState(GL10.GL_COLOR_ARRAY);
                gl.glColor4f(1f, 1f, 1f, 1f);
                gl.glEnable(GL10.GL_TEXTURE_2D);
                gl.glBindTexture(GL10.GL_TEXTURE_2D, textureIds[face]);
                cube.drawFace(gl, face);
                gl.glDisable(GL10.GL_TEXTURE_2D);
                gl.glEnableClientState(GL10.GL_COLOR_ARRAY);
            } else {
                cube.drawFace(gl, face);
            }
        }
        cube.unbind(gl);
    }

    private void applyPendingTextures(GL10 gl) {
        if (!texturesGenerated) {
            gl.glGenTextures(Cube.FACE_COUNT, textureIds, 0);
            texturesGenerated = true;
        }
        for (int face = 0; face < Cube.FACE_COUNT; face++) {
            boolean upload;
            synchronized (this) {
                upload = needsUpload[face];
            }
            if (!upload) {
                continue;
            }
            Bitmap source;
            synchronized (this) {
                source = faceBitmaps[face];
            }
            if (source != null && !source.isRecycled()) {
                uploadFaceTexture(gl, face, source);
                faceTextured[face] = true;
            }
            synchronized (this) {
                // Only clear the flag if no newer bitmap was set in the meantime.
                if (faceBitmaps[face] == source) {
                    needsUpload[face] = false;
                }
            }
        }
    }

    private void uploadFaceTexture(GL10 gl, int face, Bitmap bitmap) {
        Bitmap square = centerCropSquare(bitmap, TEXTURE_SIZE);
        gl.glBindTexture(GL10.GL_TEXTURE_2D, textureIds[face]);
        gl.glTexParameterf(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_MIN_FILTER, GL10.GL_LINEAR);
        gl.glTexParameterf(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_MAG_FILTER, GL10.GL_LINEAR);
        gl.glTexParameterf(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_WRAP_S, GL10.GL_CLAMP_TO_EDGE);
        gl.glTexParameterf(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_WRAP_T, GL10.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GL10.GL_TEXTURE_2D, 0, square, 0);
        square.recycle();
        // The source bitmap is kept for re-uploads after EGL context loss.
    }

    /** Scales and center-crops the bitmap into a square power-of-two texture. */
    private static Bitmap centerCropSquare(Bitmap bitmap, int size) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        if (width <= 0 || height <= 0) {
            return bitmap;
        }
        float scale = (float) size / Math.min(width, height);
        int scaledWidth = Math.round(width * scale);
        int scaledHeight = Math.round(height * scale);
        Bitmap scaled = Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true);
        int left = (scaledWidth - size) / 2;
        int top = (scaledHeight - size) / 2;
        Bitmap square = Bitmap.createBitmap(scaled, left, top, size, size);
        if (square != scaled) {
            scaled.recycle();
        }
        return square;
    }
}
