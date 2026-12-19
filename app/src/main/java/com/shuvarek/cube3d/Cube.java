package com.shuvarek.cube3d;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

import javax.microedition.khronos.opengles.GL10;

/**
 * Cube geometry: 6 faces, 4 vertices each, with per-vertex colors and per-vertex
 * texture coordinates, so every face can either keep its flat color or show a texture.
 */
public class Cube {

    public static final int FACE_COUNT = 6;
    private static final int VERTS_PER_FACE = 4;

    /** Face vertices in BL, BR, TR, TL order (counter-clockwise when viewed from outside). */
    private static final float[][] FACE_VERTICES = {
            // front (red)
            { -1f, -1f,  1f,   1f, -1f,  1f,   1f,  1f,  1f,  -1f,  1f,  1f },
            // back (green)
            {  1f, -1f, -1f,  -1f, -1f, -1f,  -1f,  1f, -1f,   1f,  1f, -1f },
            // left (blue)
            { -1f, -1f, -1f,  -1f, -1f,  1f,  -1f,  1f,  1f,  -1f,  1f, -1f },
            // right (yellow)
            {  1f, -1f,  1f,   1f, -1f, -1f,   1f,  1f, -1f,   1f,  1f,  1f },
            // top (magenta)
            { -1f,  1f,  1f,   1f,  1f,  1f,   1f,  1f, -1f,  -1f,  1f, -1f },
            // bottom (cyan)
            { -1f, -1f, -1f,   1f, -1f, -1f,   1f, -1f,  1f,  -1f, -1f,  1f },
    };

    /**
     * UVs for BL, BR, TR, TL. GLUtils.texImage2D puts the first bitmap row at v=0,
     * so v=0 is the top of the image.
     */
    private static final float[] FACE_UVS = {
            0f, 1f,   1f, 1f,   1f, 0f,   0f, 0f,
    };

    private static final float[][] FACE_COLORS = {
            { 1f, 0f, 0f, 1f },
            { 0f, 1f, 0f, 1f },
            { 0f, 0f, 1f, 1f },
            { 1f, 1f, 0f, 1f },
            { 1f, 0f, 1f, 1f },
            { 0f, 1f, 1f, 1f },
    };

    private final FloatBuffer vertexBuffer;
    private final FloatBuffer uvBuffer;
    private final FloatBuffer colorBuffer;
    private final ShortBuffer[] faceIndices = new ShortBuffer[FACE_COUNT];

    public Cube() {
        int totalVerts = FACE_COUNT * VERTS_PER_FACE;

        ByteBuffer vbb = ByteBuffer.allocateDirect(totalVerts * 3 * 4);
        vbb.order(ByteOrder.nativeOrder());
        vertexBuffer = vbb.asFloatBuffer();

        ByteBuffer ubb = ByteBuffer.allocateDirect(totalVerts * 2 * 4);
        ubb.order(ByteOrder.nativeOrder());
        uvBuffer = ubb.asFloatBuffer();

        ByteBuffer cbb = ByteBuffer.allocateDirect(totalVerts * 4 * 4);
        cbb.order(ByteOrder.nativeOrder());
        colorBuffer = cbb.asFloatBuffer();


        for (int face = 0; face < FACE_COUNT; face++) {
            float[] verts = FACE_VERTICES[face];
            for (int v = 0; v < VERTS_PER_FACE; v++) {
                vertexBuffer.put(verts, v * 3, 3);
                colorBuffer.put(FACE_COLORS[face]);
                uvBuffer.put(FACE_UVS, v * 2, 2);
            }
            short base = (short) (face * VERTS_PER_FACE);
            ByteBuffer ibb = ByteBuffer.allocateDirect(6 * 2);
            ibb.order(ByteOrder.nativeOrder());
            ShortBuffer indices = ibb.asShortBuffer();
            indices.put(base);
            indices.put((short) (base + 1));
            indices.put((short) (base + 2));
            indices.put(base);
            indices.put((short) (base + 2));
            indices.put((short) (base + 3));
            indices.position(0);
            faceIndices[face] = indices;
        }

        vertexBuffer.position(0);
        uvBuffer.position(0);
        colorBuffer.position(0);
    }

    public void bind(GL10 gl) {
        gl.glEnableClientState(GL10.GL_VERTEX_ARRAY);
        gl.glVertexPointer(3, GL10.GL_FLOAT, 0, vertexBuffer);
        gl.glEnableClientState(GL10.GL_COLOR_ARRAY);
        gl.glColorPointer(4, GL10.GL_FLOAT, 0, colorBuffer);
        gl.glEnableClientState(GL10.GL_TEXTURE_COORD_ARRAY);
        gl.glTexCoordPointer(2, GL10.GL_FLOAT, 0, uvBuffer);
    }

    public void unbind(GL10 gl) {
        gl.glDisableClientState(GL10.GL_TEXTURE_COORD_ARRAY);
        gl.glDisableClientState(GL10.GL_COLOR_ARRAY);
        gl.glDisableClientState(GL10.GL_VERTEX_ARRAY);
    }

    public void drawFace(GL10 gl, int face) {
        gl.glDrawElements(GL10.GL_TRIANGLES, 6, GL10.GL_UNSIGNED_SHORT, faceIndices[face]);
    }
}
