package com.stewiechen.texture.renderer.impl.yuv;

import android.opengl.GLES20;
import android.view.Surface;

import com.stewiechen.texture.renderer.IRenderer;
import com.stewiechen.texture.renderer.common.GlFloatArray;
import com.stewiechen.texture.renderer.common.Logger;
import com.stewiechen.texture.renderer.common.Point2D;
import com.stewiechen.texture.renderer.common.RGBA;
import com.stewiechen.texture.renderer.wrapper.EGLWrapper;
import com.stewiechen.texture.renderer.wrapper.GLProgramWrapper;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

public class YUVRenderer implements IRenderer {

    private static final String TAG = "YUVRenderer";

    private static final int RENDERER_TYPE = 1;

    private boolean isAttach = false;

    private final GlFloatArray vertexArray = new GlFloatArray();
    private final GlFloatArray rgbArray = new GlFloatArray();
    private boolean surfaceSizeChanged = false;
    private int surfaceWidth = 0;
    private int surfaceHeight = 0;
    private final EGLWrapper eglWrapper = new EGLWrapper();
    private int shaderProgram = 0;
    private final int[] textureId = new int[3];
    private int aPositionLocation = 0;
    private int aTextureLocation = 0;
    private int uAlphaLocation = 0;
    private int uSamplerYLocation = 0;
    private int uSamplerULocation = 0;
    private int uSamplerVLocation = 0;
    private int uConvertMatrixLocation = 0;
    private int uConvertOffsetLocation = 0;

    private int videoWidth;
    private int videoHeight;
    private int unpackAlign = 4;
    private ByteBuffer y;
    private ByteBuffer u;
    private ByteBuffer v;

    private float alpha = 1.0f;
    private int rotation = 0;

    @Override
    public void attach(Surface surface) {
        eglWrapper.attach(surface);
        isAttach = true;
        initRender();
    }

    @Override
    public boolean isAttach() {
        return isAttach;
    }

    @Override
    public void inYUV(int width, int height, byte[] yData, byte[] uData, byte[] vData) {
        Logger.d(TAG, "render yuv width: %d, height: %d", width, height);
        videoWidth = width;
        videoHeight = height;
        this.y = ByteBuffer.wrap(yData);
        this.u = ByteBuffer.wrap(uData);
        this.v = ByteBuffer.wrap(vData);

        int uvWidth = videoWidth / 2;
        // 当视频帧的u或者v分量的宽度不能被4整除时，用默认的4字节对齐会导致存取最后一行时越界，所以在向GPU传输数据前指定对齐方式
        if (uvWidth % 4 != 0) {
            if (uvWidth % 2 == 0) {
                this.unpackAlign = 2;
            } else {
                this.unpackAlign = 1;
            }
        }
    }

    @Override
    public void setAlpha(float alpha) {
        Logger.d(TAG, "alpha: %f", alpha);
        this.alpha = alpha;
    }

    @Override
    public void setRotation(int rotation) {
        Logger.d(TAG, "rotation: %d", rotation);
        this.rotation = rotation;
    }

    @Override
    public void renderFrame() {
        GLES20.glClearColor(RGBA.BLACK.r(), RGBA.BLACK.g(), RGBA.BLACK.b(), RGBA.BLACK.a());
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        // 如果大小发生变化且宽高有效
        if (surfaceSizeChanged && surfaceWidth > 0 && surfaceHeight > 0) {
            // 标记大小变化已处理
            surfaceSizeChanged = false;

            // 设置视口为新的宽度和高度
            GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight);
            Logger.d(TAG, "viewport: %dx%d", surfaceWidth, surfaceHeight);
        }
        draw();
    }

    @Override
    public void clearFrame() {
        Logger.d(TAG, "clear frame");
        GLES20.glClearColor(RGBA.BLACK.r(), RGBA.BLACK.g(), RGBA.BLACK.b(), RGBA.BLACK.a());
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        swapBuffers();
    }

    @Override
    public void updateViewport(int width, int height) {
        if (width <= 0 || height <= 0) return;
        surfaceSizeChanged = true;
        surfaceWidth = width;
        surfaceHeight = height;
    }

    @Override
    public void destroy() {
        releaseTexture();
        eglWrapper.release();
    }

    @Override
    public void swapBuffers() {
        eglWrapper.swapBuffers();
    }

    @Override
    public int getType() {
        Logger.d(TAG, "%s: %d", TAG, RENDERER_TYPE);
        return RENDERER_TYPE;
    }

    public void initRender() {
        shaderProgram = GLProgramWrapper.createProgram(YUVShader.VERTEX_SHADER, YUVShader.FRAGMENT_SHADER);
        // 获取顶点坐标字段
        aPositionLocation = GLES20.glGetAttribLocation(shaderProgram, "vPosition");
        // 获取纹理坐标字段
        aTextureLocation = GLES20.glGetAttribLocation(shaderProgram, "vTexCoordinate");

        // 获取YUV字段
        uSamplerYLocation = GLES20.glGetUniformLocation(shaderProgram, "sampler_y");
        uSamplerULocation = GLES20.glGetUniformLocation(shaderProgram, "sampler_u");
        uSamplerVLocation = GLES20.glGetUniformLocation(shaderProgram, "sampler_v");
        uConvertMatrixLocation = GLES20.glGetUniformLocation(shaderProgram, "convertMatrix");
        uConvertOffsetLocation = GLES20.glGetUniformLocation(shaderProgram, "offset");
        uAlphaLocation = GLES20.glGetUniformLocation(shaderProgram, "alpha");
        // 创建3个纹理
        GLES20.glGenTextures(textureId.length, textureId, 0);

        // 绑定纹理
        for (int id : textureId) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        }
    }

    private void draw() {
        if (videoWidth > 0 && videoHeight > 0 && y != null && u != null && v != null) {
            vertexArray.setArray(YUVShader.VERTEX_COORDINATE);
            rgbArray.setArray(textureCoordinate());

            GLES20.glUseProgram(shaderProgram);
            vertexArray.setVertexAttribPointer(aPositionLocation);
            rgbArray.setVertexAttribPointer(aTextureLocation);

            Logger.d(TAG, "unpack align: %d", unpackAlign);
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, unpackAlign);

            // 激活纹理0来绑定y数据
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId[0]);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, videoWidth, videoHeight, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, y);

            // 激活纹理1来绑定u数据
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId[1]);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, videoWidth / 2, videoHeight / 2, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, u);

            // 激活纹理2来绑定v数据
            GLES20.glActiveTexture(GLES20.GL_TEXTURE2);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId[2]);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, videoWidth / 2, videoHeight / 2, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, v);

            // 给fragment_shader里面yuv变量设置值   0 1 标识纹理x
            GLES20.glUniform1i(uSamplerYLocation, 0);
            GLES20.glUniform1i(uSamplerULocation, 1);
            GLES20.glUniform1i(uSamplerVLocation, 2);

            GLES20.glUniform3fv(uConvertOffsetLocation, 1, FloatBuffer.wrap(YUVShader.YUV_OFFSET));
            GLES20.glUniformMatrix3fv(uConvertMatrixLocation, 1, false, YUVShader.YUV_MATRIX, 0);

            GLES20.glUniform1f(uAlphaLocation, alpha);

            // 绘制
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);


            y.clear();
            u.clear();
            v.clear();
            y = null;
            u = null;
            v = null;
            GLES20.glDisableVertexAttribArray(aPositionLocation);
            GLES20.glDisableVertexAttribArray(aTextureLocation);
        }
    }

    private float[] textureCoordinate() {
        Point2D p1 = new Point2D(0f, 0f);
        Point2D p2 = new Point2D(0f, 1f);
        Point2D p3 = new Point2D(1f, 0f);
        Point2D p4 = new Point2D(1f, 1f);

        // 由于OpenGL绘制是绘制三角形，并取三角形顶点，那么，我们就要按照画三角形的方式设计纹理坐标
        // 简而言之，要让四个顶点呈对角线连接
        // 并且，以{p1, p2, p3, p4}为例，如果旋转90度，那么由N -> Z，画的方向反过来
        return switch (rotation) {
            case -90 -> new float[]{
                    p3.x(), p3.y(),
                    p1.x(), p1.y(),
                    p4.x(), p4.y(),
                    p2.x(), p2.y()
            };
            case 90 -> new float[]{
                    p2.x(), p2.y(),
                    p4.x(), p4.y(),
                    p1.x(), p1.y(),
                    p3.x(), p3.y()
            };
            case -180, 180 -> new float[]{
                    p2.x(), p2.y(),
                    p1.x(), p1.y(),
                    p4.x(), p4.y(),
                    p3.x(), p3.y()
            };
            case -270 -> new float[]{
                    p4.x(), p4.y(),
                    p2.x(), p2.y(),
                    p3.x(), p3.y(),
                    p1.x(), p1.y()
            };
            case 270 -> new float[]{
                    p1.x(), p1.y(),
                    p3.x(), p3.y(),
                    p2.x(), p2.y(),
                    p4.x(), p4.y()
            };
            default -> new float[]{
                    p1.x(), p1.y(),
                    p2.x(), p2.y(),
                    p3.x(), p3.y(),
                    p4.x(), p4.y()
            };
        };
    }

    public void releaseTexture() {
        GLES20.glDeleteTextures(textureId.length, textureId, 0);
    }
}
