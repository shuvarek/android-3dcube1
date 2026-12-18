package com.shuvarek.cube3d;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

import android.opengl.GLSurfaceView;
import android.opengl.GLU;

public class CubeRenderer implements GLSurfaceView.Renderer {

    private static final float TOUCH_SCALE_FACTOR = 0.35f;
    private static final float VIEW_EXTENT = 1.2f;
    private static final float EYE_Z = 5f;

    private final Cube cube = new Cube();
    private float angleX = 0f;
    private float angleY = 0f;

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        gl.glDisable(GL10.GL_DITHER);
        gl.glEnable(GL10.GL_DEPTH_TEST);
        gl.glDepthFunc(GL10.GL_LEQUAL);
        gl.glEnable(GL10.GL_CULL_FACE);
        gl.glShadeModel(GL10.GL_SMOOTH);
        gl.glClearColor(0.08f, 0.08f, 0.12f, 1f);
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

    public void onTouchDrag(float dx, float dy) {
        synchronized (this) {
            angleX = normalize(angleX + dy * TOUCH_SCALE_FACTOR);
            angleY = normalize(angleY + dx * TOUCH_SCALE_FACTOR);
        }
    }

    private static float normalize(float angle) {
        angle %= 360f;
        if (angle < 0f) angle += 360f;
        return angle;
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        gl.glClear(GL10.GL_COLOR_BUFFER_BIT | GL10.GL_DEPTH_BUFFER_BIT);
        gl.glMatrixMode(GL10.GL_MODELVIEW);
        gl.glLoadIdentity();
        GLU.gluLookAt(gl, 0f, 0f, EYE_Z, 0f, 0f, 0f, 0f, 1f, 0f);
        float ax;
        float ay;
        synchronized (this) {
            ax = angleX;
            ay = angleY;
        }
        gl.glRotatef(ax, 1f, 0f, 0f);
        gl.glRotatef(ay, 0f, 1f, 0f);
        cube.draw(gl);
    }
}
