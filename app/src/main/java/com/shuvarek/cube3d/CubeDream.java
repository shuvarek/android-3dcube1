package com.shuvarek.cube3d;

import android.opengl.GLSurfaceView;
import android.service.dreams.DreamService;
import android.view.MotionEvent;

/**
 * Screen saver (Daydream) showing the bouncing 3D ball.
 *
 * Enabled under Settings -> Display -> Screen saver; it runs automatically
 * when the tablet is idle, charging or docked. Reuses the exact same
 * {@link SphereRenderer} as the main activity, with the jump animation
 * switched on from the start. Touch drag still rotates the ball.
 */
public class CubeDream extends DreamService {

    private SphereRenderer renderer;
    private float lastTouchX;
    private float lastTouchY;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(true);
        setFullscreen(true);

        renderer = new SphereRenderer();
        GLSurfaceView glSurfaceView = new GLSurfaceView(this);
        glSurfaceView.setEGLContextClientVersion(1);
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
        setContentView(glSurfaceView);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        // The whole point of the screen saver: the ball bounces on its own.
        renderer.setAnimationEnabled(true);
    }
}
