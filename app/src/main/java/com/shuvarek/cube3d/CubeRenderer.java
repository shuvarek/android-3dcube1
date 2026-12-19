package com.shuvarek.cube3d;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

import android.opengl.GLSurfaceView;
import android.opengl.GLU;
import android.opengl.Matrix;

public class CubeRenderer implements GLSurfaceView.Renderer {

    private static final float TOUCH_SCALE_FACTOR = 0.35f;
    private static final float VIEW_EXTENT = 1.2f;
    private static final float EYE_Z = 5f;
    private static final int MATRIX_SIZE = 16;

    private final Cube cube = new Cube();

    /** Accumulated rotation, column-major 4x4, in world (screen) axes. */
    private final float[] rotation = new float[MATRIX_SIZE];
    private final float[] delta = new float[MATRIX_SIZE];
    private final float[] product = new float[MATRIX_SIZE];
    private final float[] renderMatrix = new float[MATRIX_SIZE];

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

    @Override
    public void onDrawFrame(GL10 gl) {
        gl.glClear(GL10.GL_COLOR_BUFFER_BIT | GL10.GL_DEPTH_BUFFER_BIT);
        gl.glMatrixMode(GL10.GL_MODELVIEW);
        gl.glLoadIdentity();
        GLU.gluLookAt(gl, 0f, 0f, EYE_Z, 0f, 0f, 0f, 0f, 1f, 0f);
        synchronized (this) {
            System.arraycopy(rotation, 0, renderMatrix, 0, MATRIX_SIZE);
        }
        gl.glMultMatrixf(renderMatrix, 0);
        cube.draw(gl);
    }
}
