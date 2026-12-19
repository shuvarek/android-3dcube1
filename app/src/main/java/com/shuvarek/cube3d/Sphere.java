package com.shuvarek.cube3d;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

import javax.microedition.khronos.opengles.GL10;

/**
 * UV sphere (lat-long). Texture coordinates map an equirectangular atlas:
 * u = longitude (-180..180 deg), v = latitude (90..-90 deg, v=0 at the north pole).
 */
public class Sphere {

    private static final int SLICES = 64;
    private static final int STACKS = 32;
    private static final float RADIUS = 1f;

    private final FloatBuffer vertexBuffer;
    private final FloatBuffer uvBuffer;
    private final ShortBuffer indexBuffer;
    private final int indexCount;

    public Sphere() {
        int cols = SLICES + 1;
        int rows = STACKS + 1;
        int vertexCount = rows * cols;

        ByteBuffer vbb = ByteBuffer.allocateDirect(vertexCount * 3 * 4);
        vbb.order(ByteOrder.nativeOrder());
        vertexBuffer = vbb.asFloatBuffer();

        ByteBuffer ubb = ByteBuffer.allocateDirect(vertexCount * 2 * 4);
        ubb.order(ByteOrder.nativeOrder());
        uvBuffer = ubb.asFloatBuffer();

        for (int j = 0; j < rows; j++) {
            float v = (float) j / STACKS;
            double lat = Math.PI / 2 - Math.PI * v;
            float cl = (float) Math.cos(lat);
            float sl = (float) Math.sin(lat);
            for (int i = 0; i < cols; i++) {
                float u = (float) i / SLICES;
                double lon = -Math.PI + 2 * Math.PI * u;
                vertexBuffer.put(RADIUS * cl * (float) Math.sin(lon));
                vertexBuffer.put(RADIUS * sl);
                vertexBuffer.put(RADIUS * cl * (float) Math.cos(lon));
                uvBuffer.put(u);
                uvBuffer.put(v);
            }
        }
        vertexBuffer.position(0);
        uvBuffer.position(0);

        indexCount = SLICES * STACKS * 6;
        ByteBuffer ibb = ByteBuffer.allocateDirect(indexCount * 2);
        ibb.order(ByteOrder.nativeOrder());
        indexBuffer = ibb.asShortBuffer();

        for (int j = 0; j < STACKS; j++) {
            for (int i = 0; i < SLICES; i++) {
                short a = (short) (j * cols + i);        // top-left
                short b = (short) (a + 1);               // top-right
                short c = (short) (a + cols);            // bottom-left
                short d = (short) (c + 1);               // bottom-right
                indexBuffer.put(a);
                indexBuffer.put(c);
                indexBuffer.put(d);
                indexBuffer.put(a);
                indexBuffer.put(d);
                indexBuffer.put(b);
            }
        }
        indexBuffer.position(0);
    }

    public int getIndexCount() {
        return indexCount;
    }

    public void bind(GL10 gl) {
        gl.glEnableClientState(GL10.GL_VERTEX_ARRAY);
        gl.glVertexPointer(3, GL10.GL_FLOAT, 0, vertexBuffer);
        gl.glEnableClientState(GL10.GL_TEXTURE_COORD_ARRAY);
        gl.glTexCoordPointer(2, GL10.GL_FLOAT, 0, uvBuffer);
    }

    public void unbind(GL10 gl) {
        gl.glDisableClientState(GL10.GL_TEXTURE_COORD_ARRAY);
        gl.glDisableClientState(GL10.GL_VERTEX_ARRAY);
    }

    public void draw(GL10 gl) {
        gl.glDrawElements(GL10.GL_TRIANGLES, indexCount, GL10.GL_UNSIGNED_SHORT, indexBuffer);
    }
}
