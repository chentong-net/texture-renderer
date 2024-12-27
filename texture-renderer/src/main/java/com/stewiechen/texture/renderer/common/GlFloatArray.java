package com.stewiechen.texture.renderer.common;

import android.opengl.GLES20;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

public class GlFloatArray {

    public float[] array = new float[8];

    private final FloatBuffer floatBuffer;

    public GlFloatArray() {
        floatBuffer = ByteBuffer
                .allocateDirect(array.length * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(array);
    }

    public void setArray(float[] array) {
        floatBuffer.position(0);
        floatBuffer.put(array);
    }

    public void setVertexAttribPointer(int attributeLocation) {
        floatBuffer.position(0);
        GLES20.glVertexAttribPointer(attributeLocation, 2, GLES20.GL_FLOAT, false, 0, floatBuffer);
        GLES20.glEnableVertexAttribArray(attributeLocation);
    }
}
