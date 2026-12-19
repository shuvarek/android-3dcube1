package com.shuvarek.cube3d;

import android.graphics.Bitmap;
import android.opengl.GLSurfaceView;
import android.service.dreams.DreamService;
import android.view.GestureDetector;
import android.view.MotionEvent;

/**
 * Screen saver (Daydream) showing the bouncing 3D ball.
 *
 * Enabled under Settings -> Display -> Screen saver; it runs automatically
 * when the tablet is idle, charging or docked. Reuses the exact same
 * {@link SphereRenderer} as the main activity, loads the same saved face
 * photos ({@link FaceStorage}) and starts with the jump animation switched
 * on. Touch drag rotates the ball; double-tap exits the dream.
 */
public class CubeDream extends DreamService {

    private SphereRenderer renderer;
    private GestureDetector gestureDetector;
    private float lastTouchX;
    private float lastTouchY;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(true);
        // Keep system bars visible so the Back button stays reachable.
        setFullscreen(false);

        renderer = new SphereRenderer();
        for (int face = 0; face < 6; face++) {
            Bitmap saved = FaceStorage.loadFace(this, face);
            if (saved != null) {
                renderer.setFaceTexture(face, saved);
            }
        }

        gestureDetector = new GestureDetector(this,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        finish(); // Leave the dream, back to wherever we came from.
                        return true;
                    }
                });

        GLSurfaceView glSurfaceView = new GLSurfaceView(this);
        glSurfaceView.setEGLContextClientVersion(1);
        glSurfaceView.setPreserveEGLContextOnPause(true);
        glSurfaceView.setRenderer(renderer);
        glSurfaceView.setOnTouchListener((view, event) -> {
            gestureDetector.onTouchEvent(event);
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
        setContentView(glSurfaceView);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        // The whole point of the screen saver: the ball bounces on its own.
        renderer.setAnimationEnabled(true);
    }
}
