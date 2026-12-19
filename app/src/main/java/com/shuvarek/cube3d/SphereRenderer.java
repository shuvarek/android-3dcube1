package com.shuvarek.cube3d;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

import android.graphics.Bitmap;
import android.opengl.GLSurfaceView;
import android.opengl.GLU;
import android.opengl.GLUtils;
import android.opengl.Matrix;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Renders a sphere whose texture is an equirectangular atlas rebuilt from the six
 * cube-face photos: every point of the sphere shows the photo pixel that the same
 * direction had on the cube, so photos keep their original cube positions.
 */
public class SphereRenderer implements GLSurfaceView.Renderer {

    private static final float TOUCH_SCALE_FACTOR = 0.35f;
    private static final float VIEW_EXTENT = 1.1f;
    private static final float EYE_Z = 7f;
    private static final float NEAR_PLANE = 3f;
    private static final float FAR_PLANE = 12f;
    private static final int MATRIX_SIZE = 16;
    private static final int ATLAS_WIDTH = 2048;
    private static final int ATLAS_HEIGHT = 1024;
    private static final int MAX_PHOTO_SIZE = 1024;

    // --- Jump animation: ball bouncing inside a theoretical cube ---
    private static final float BOUND = 2.6f;          // theoretical cube half-extent
    private static final float BALL_RADIUS = 1f;
    private static final float GRAVITY = 7f;
    private static final float MIN_APEX = 2.1f;       // hop height range (center rise)
    private static final float MAX_APEX = 2.45f;      // keeps the apex below the ceiling
    private static final float MIN_HOP_SPEED = 1.8f;  // horizontal speed range
    private static final float MAX_HOP_SPEED = 3.8f;
    private static final float RETURN_RATE = 4f;      // exponential return-to-center rate
    private static final float SPIN_X_DEG_PER_SEC = 40f;
    private static final float SPIN_Y_DEG_PER_SEC = 55f;

    private static final int STATE_IDLE = 0;
    private static final int STATE_HOPPING = 1;
    private static final int STATE_RETURNING = 2;

    /** Pre-extracted pixels of one face photo (immutable, safe to sample on any thread). */
    private static final class FacePhoto {
        final int[] pixels;
        final int width;
        final int height;

        FacePhoto(int[] pixels, int width, int height) {
            this.pixels = pixels;
            this.width = width;
            this.height = height;
        }
    }

    private static final int[] FACE_COLORS_INT = {
            0xFFFF0000, // front — red
            0xFF00FF00, // back — green
            0xFF0000FF, // left — blue
            0xFFFFFF00, // right — yellow
            0xFFFF00FF, // top — magenta
            0xFF00FFFF, // bottom — cyan
    };

    private final Sphere sphere = new Sphere();

    /** Accumulated rotation, column-major 4x4, in world (screen) axes. */
    private final float[] rotation = new float[MATRIX_SIZE];
    private final float[] delta = new float[MATRIX_SIZE];
    private final float[] product = new float[MATRIX_SIZE];
    private final float[] renderMatrix = new float[MATRIX_SIZE];

    private final int[] textureIds = new int[1];
    private boolean textureGenerated;

    private final FacePhoto[] facePhotos = new FacePhoto[Cube.FACE_COUNT];
    private final ExecutorService atlasExecutor = Executors.newSingleThreadExecutor();
    private Bitmap atlasBitmap;
    private Bitmap uploadedAtlas;
    private boolean needsUpload;

    private final float[] position = new float[3];
    private final float[] velocity = new float[3];
    private final float[] renderPosition = new float[3];
    private int animState = STATE_IDLE;
    private boolean animationRequested;
    private long lastFrameNanos;

    public SphereRenderer() {
        Matrix.setIdentityM(rotation, 0);
        atlasBitmap = buildAtlas(new FacePhoto[Cube.FACE_COUNT]);
        needsUpload = true;
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        gl.glDisable(GL10.GL_DITHER);
        gl.glEnable(GL10.GL_DEPTH_TEST);
        gl.glDepthFunc(GL10.GL_LEQUAL);
        gl.glDisable(GL10.GL_CULL_FACE);
        gl.glShadeModel(GL10.GL_SMOOTH);
        gl.glClearColor(0.08f, 0.08f, 0.12f, 1f);
        gl.glEnable(GL10.GL_TEXTURE_2D);
        gl.glColor4f(1f, 1f, 1f, 1f);
        // Texture contents do not survive an EGL context change; the retained
        // atlas is re-uploaded on the next frame.
        textureGenerated = false;
        synchronized (this) {
            needsUpload = true;
        }
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        gl.glViewport(0, 0, width, height);
        float ratio = (float) width / height;
        gl.glMatrixMode(GL10.GL_PROJECTION);
        gl.glLoadIdentity();
        if (width >= height) {
            gl.glFrustumf(-VIEW_EXTENT * ratio, VIEW_EXTENT * ratio,
                    -VIEW_EXTENT, VIEW_EXTENT, NEAR_PLANE, FAR_PLANE);
        } else {
            gl.glFrustumf(-VIEW_EXTENT, VIEW_EXTENT,
                    -VIEW_EXTENT / ratio, VIEW_EXTENT / ratio, NEAR_PLANE, FAR_PLANE);
        }
    }

    /**
     * Applies a drag as a rotation around fixed screen axes (trackball style),
     * identical to the cube renderer.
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

    /** Toggles the jump animation. Safe to call from any thread. */
    public void setAnimationEnabled(boolean enabled) {
        synchronized (this) {
            animationRequested = enabled;
            if (enabled && animState != STATE_HOPPING) {
                startHop();
                animState = STATE_HOPPING;
            } else if (!enabled && animState == STATE_HOPPING) {
                animState = STATE_RETURNING;
            }
        }
    }

    public boolean isAnimationEnabled() {
        synchronized (this) {
            return animationRequested;
        }
    }

    /** Starts a new parabolic hop in a random direction (must hold the lock). */
    private void startHop() {
        double angle = Math.random() * 2 * Math.PI;
        float speed = MIN_HOP_SPEED + (float) Math.random() * (MAX_HOP_SPEED - MIN_HOP_SPEED);
        velocity[0] = (float) Math.cos(angle) * speed;
        velocity[2] = (float) Math.sin(angle) * speed;
        float apex = MIN_APEX + (float) Math.random() * (MAX_APEX - MIN_APEX);
        velocity[1] = (float) Math.sqrt(2 * GRAVITY * apex);
    }

    /** Advances the jump physics; runs on the GL thread (must hold the lock). */
    private void updateAnimation(float dt) {
        if (animState == STATE_HOPPING && dt > 0f) {
            velocity[1] -= GRAVITY * dt;
            position[0] += velocity[0] * dt;
            position[1] += velocity[1] * dt;
            position[2] += velocity[2] * dt;
            float limit = BOUND - BALL_RADIUS;
            if (position[0] > limit) {
                position[0] = limit;
                velocity[0] = -velocity[0];
            } else if (position[0] < -limit) {
                position[0] = -limit;
                velocity[0] = -velocity[0];
            }
            if (position[2] > limit) {
                position[2] = limit;
                velocity[2] = -velocity[2];
            } else if (position[2] < -limit) {
                position[2] = -limit;
                velocity[2] = -velocity[2];
            }
            float floor = -(BOUND - BALL_RADIUS);
            if (position[1] <= floor && velocity[1] < 0f) {
                position[1] = floor;
                startHop(); // land -> immediately hop again in a new random direction
            }
        } else if (animState == STATE_RETURNING && dt > 0f) {
            float k = 1f - (float) Math.exp(-RETURN_RATE * dt);
            float distance = 0f;
            for (int i = 0; i < 3; i++) {
                position[i] += (0f - position[i]) * k;
                distance += Math.abs(position[i]);
            }
            if (distance < 0.01f) {
                position[0] = 0f;
                position[1] = 0f;
                position[2] = 0f;
                animState = STATE_IDLE;
            }
        }
    }

    /** Free spin while hopping (must hold the lock). */
    private void applyAutoSpin(float dt) {
        if (animState != STATE_HOPPING || dt <= 0f) {
            return;
        }
        Matrix.setRotateM(delta, 0, SPIN_X_DEG_PER_SEC * dt, 1f, 0f, 0f);
        Matrix.multiplyMM(product, 0, delta, 0, rotation, 0);
        System.arraycopy(product, 0, rotation, 0, MATRIX_SIZE);
        Matrix.setRotateM(delta, 0, SPIN_Y_DEG_PER_SEC * dt, 0f, 1f, 0f);
        Matrix.multiplyMM(product, 0, delta, 0, rotation, 0);
        System.arraycopy(product, 0, rotation, 0, MATRIX_SIZE);
    }

    /**
     * Sets a photo on a "face" (cube direction). Safe to call from any thread;
     * the atlas is rebuilt on a background thread and uploaded on the GL thread.
     */
    public void setFaceTexture(int face, Bitmap bitmap) {
        if (face < 0 || face >= Cube.FACE_COUNT || bitmap == null || bitmap.isRecycled()) {
            return;
        }
        FacePhoto photo = extractPhoto(bitmap);
        final FacePhoto[] snapshot = new FacePhoto[Cube.FACE_COUNT];
        synchronized (this) {
            facePhotos[face] = photo;
            System.arraycopy(facePhotos, 0, snapshot, 0, Cube.FACE_COUNT);
        }
        atlasExecutor.execute(() -> {
            Bitmap atlas = buildAtlas(snapshot);
            synchronized (this) {
                atlasBitmap = atlas;
                needsUpload = true;
            }
        });
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        gl.glClear(GL10.GL_COLOR_BUFFER_BIT | GL10.GL_DEPTH_BUFFER_BIT);

        uploadPendingAtlas(gl);

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0f : (now - lastFrameNanos) / 1000000000f;
        lastFrameNanos = now;
        if (dt > 0.05f) {
            dt = 0.05f; // avoid physics jumps after long pauses
        }

        gl.glMatrixMode(GL10.GL_MODELVIEW);
        gl.glLoadIdentity();
        GLU.gluLookAt(gl, 0f, 0f, EYE_Z, 0f, 0f, 0f, 0f, 1f, 0f);
        synchronized (this) {
            updateAnimation(dt);
            applyAutoSpin(dt);
            System.arraycopy(rotation, 0, renderMatrix, 0, MATRIX_SIZE);
            System.arraycopy(position, 0, renderPosition, 0, 3);
        }
        gl.glTranslatef(renderPosition[0], renderPosition[1], renderPosition[2]);
        gl.glMultMatrixf(renderMatrix, 0);

        sphere.bind(gl);
        sphere.draw(gl);
        sphere.unbind(gl);
    }

    private void uploadPendingAtlas(GL10 gl) {
        Bitmap toUpload;
        synchronized (this) {
            if (!needsUpload) {
                return;
            }
            toUpload = atlasBitmap;
        }
        if (toUpload == null || toUpload.isRecycled()) {
            return;
        }
        if (!textureGenerated) {
            gl.glGenTextures(1, textureIds, 0);
            textureGenerated = true;
        }
        gl.glBindTexture(GL10.GL_TEXTURE_2D, textureIds[0]);
        gl.glTexParameterf(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_MIN_FILTER, GL10.GL_LINEAR);
        gl.glTexParameterf(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_MAG_FILTER, GL10.GL_LINEAR);
        gl.glTexParameterf(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_WRAP_S, GL10.GL_CLAMP_TO_EDGE);
        gl.glTexParameterf(GL10.GL_TEXTURE_2D, GL10.GL_TEXTURE_WRAP_T, GL10.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GL10.GL_TEXTURE_2D, 0, toUpload, 0);
        synchronized (this) {
            needsUpload = false;
        }
        Bitmap previous = uploadedAtlas;
        uploadedAtlas = toUpload;
        if (previous != null && previous != uploadedAtlas) {
            previous.recycle();
        }
    }

    /** Downsamples the decoded photo and extracts its pixels for fast sampling. */
    private static FacePhoto extractPhoto(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int maxSide = Math.max(width, height);
        Bitmap scaled = bitmap;
        if (maxSide > MAX_PHOTO_SIZE) {
            float scale = (float) MAX_PHOTO_SIZE / maxSide;
            scaled = Bitmap.createScaledBitmap(bitmap,
                    Math.round(width * scale), Math.round(height * scale), true);
        }
        int[] pixels = new int[scaled.getWidth() * scaled.getHeight()];
        scaled.getPixels(pixels, 0, scaled.getWidth(), 0, 0, scaled.getWidth(), scaled.getHeight());
        FacePhoto photo = new FacePhoto(pixels, scaled.getWidth(), scaled.getHeight());
        if (scaled != bitmap) {
            scaled.recycle();
        }
        return photo;
    }

    /**
     * Builds the equirectangular atlas: for every pixel, computes the direction from
     * the sphere center, finds the cube face that direction hits, and samples that
     * face's photo (or its fallback color) at the corresponding cube-face point.
     */
    private static Bitmap buildAtlas(FacePhoto[] photos) {
        final int w = ATLAS_WIDTH;
        final int h = ATLAS_HEIGHT;
        int[][] pixels = new int[Cube.FACE_COUNT][];
        int[][] dims = new int[Cube.FACE_COUNT][2];
        for (int face = 0; face < Cube.FACE_COUNT; face++) {
            if (photos[face] != null) {
                pixels[face] = photos[face].pixels;
                dims[face][0] = photos[face].width;
                dims[face][1] = photos[face].height;
            }
        }

        float[] sinLon = new float[w];
        float[] cosLon = new float[w];
        for (int i = 0; i < w; i++) {
            double lon = -Math.PI + 2 * Math.PI * (i + 0.5) / w;
            sinLon[i] = (float) Math.sin(lon);
            cosLon[i] = (float) Math.cos(lon);
        }

        int[] out = new int[w * h];
        for (int j = 0; j < h; j++) {
            double lat = Math.PI / 2 - Math.PI * (j + 0.5) / h;
            float cl = (float) Math.cos(lat);
            float y = (float) Math.sin(lat);
            float ay = Math.abs(y);
            int rowBase = j * w;
            for (int i = 0; i < w; i++) {
                float x = cl * sinLon[i];
                float z = cl * cosLon[i];
                float ax = Math.abs(x);
                float az = Math.abs(z);
                int color;
                if (az >= ax && az >= ay) {
                    if (z >= 0f) {
                        color = sampleFace(pixels, dims, 0, (x / z + 1f) / 2f, (y / z + 1f) / 2f);
                    } else {
                        float s = -z;
                        color = sampleFace(pixels, dims, 1, (1f - x / s) / 2f, (y / s + 1f) / 2f);
                    }
                } else if (ax >= ay) {
                    if (x >= 0f) {
                        color = sampleFace(pixels, dims, 3, (1f - z / x) / 2f, (y / x + 1f) / 2f);
                    } else {
                        float s = -x;
                        color = sampleFace(pixels, dims, 2, (z / s + 1f) / 2f, (y / s + 1f) / 2f);
                    }
                } else {
                    if (y >= 0f) {
                        color = sampleFace(pixels, dims, 4, (x / y + 1f) / 2f, (z / y + 1f) / 2f);
                    } else {
                        float s = -y;
                        color = sampleFace(pixels, dims, 5, (x / s + 1f) / 2f, (1f - z / s) / 2f);
                    }
                }
                out[rowBase + i] = color;
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888);
    }

    private static int sampleFace(int[][] pixels, int[][] dims, int face, float u, float v) {
        int[] source = pixels[face];
        if (source == null) {
            return FACE_COLORS_INT[face];
        }
        int width = dims[face][0];
        int height = dims[face][1];
        int px = (int) (u * (width - 1) + 0.5f);
        int py = (int) ((1f - v) * (height - 1) + 0.5f);
        if (px < 0) {
            px = 0;
        } else if (px >= width) {
            px = width - 1;
        }
        if (py < 0) {
            py = 0;
        } else if (py >= height) {
            py = height - 1;
        }
        return source[py * width + px];
    }
}
