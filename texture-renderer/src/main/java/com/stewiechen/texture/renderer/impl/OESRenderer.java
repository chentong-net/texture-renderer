package com.stewiechen.texture.renderer.impl;

import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.view.Surface;

import com.stewiechen.texture.renderer.IRenderer;
import com.stewiechen.texture.renderer.common.GlFloatArray;
import com.stewiechen.texture.renderer.common.RGBA;
import com.stewiechen.texture.renderer.wrapper.EGLWrapper;
import com.stewiechen.texture.renderer.wrapper.GLProgramWrapper;

public class OESRenderer implements IRenderer {

    private static final String TAG = "OESRenderer";

    private final GlFloatArray vertexArray = new GlFloatArray();
    private final GlFloatArray rgbArray = new GlFloatArray();
    private boolean surfaceSizeChanged = false;
    private int surfaceWidth = 0;
    private int surfaceHeight = 0;
    private final EGLWrapper eglWrapper = new EGLWrapper();
    private int shaderProgram = 0;
    private final int[] genTexture = new int[1];
    private int uTextureLocation = 0;
    private int aPositionLocation = 0;
    private int aTextureRgbLocation = 0;

    public OESRenderer(Surface surface) {
        eglWrapper.init(surface);
        initRenderer();
    }

    /**
     * 初始化渲染环境，获取shader字段，创建绑定纹理
     */
    public void initRenderer() {
        shaderProgram = GLProgramWrapper.createProgram(OESShader.VERTEX_SHADER, OESShader.FRAGMENT_SHADER);

        // 获取 Uniform 和 Attribute 变量的位置
        uTextureLocation = GLES20.glGetUniformLocation(shaderProgram, "texture");
        aPositionLocation = GLES20.glGetAttribLocation(shaderProgram, "vPosition");
        aTextureRgbLocation = GLES20.glGetAttribLocation(shaderProgram, "vTexCoordinateRgb");

        // 生成纹理
        GLES20.glGenTextures(genTexture.length, genTexture, 0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, genTexture[0]);

        // 设置纹理参数
        GLES20.glTexParameterf(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
        GLES20.glTexParameterf(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    public void releaseTexture() {
        GLES20.glDeleteTextures(genTexture.length, genTexture, 0);
    }

    private void draw() {
        vertexArray.setArray(OESShader.VERTEX_COORDINATE);
        rgbArray.setArray(OESShader.TEXTURE_COORDINATE);

        GLES20.glUseProgram(shaderProgram);
        // 设置顶点坐标
        vertexArray.setVertexAttribPointer(aPositionLocation);
        // 绑定纹理
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, genTexture[0]);
        GLES20.glUniform1i(uTextureLocation, 0);

        // 设置纹理坐标
        // rgb 通道坐标
        rgbArray.setVertexAttribPointer(aTextureRgbLocation);

        // draw
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }

    @Override
    public void renderFrame() {
        // 设置清屏颜色为黑色（RGBA：0.0f, 0.0f, 0.0f, 0.0f）
        GLES20.glClearColor(RGBA.BLACK.r, RGBA.BLACK.g, RGBA.BLACK.b, RGBA.BLACK.a);

        // 清除颜色缓冲区，准备绘制新的帧
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);

        // 如果大小发生变化且宽高有效
        if (surfaceSizeChanged && surfaceWidth > 0 && surfaceHeight > 0) {
            // 标记大小变化已处理
            surfaceSizeChanged = false;

            // 设置视口为新的宽度和高度
            GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight);
        }

        // 执行绘制操作
        draw();
    }

    @Override
    public void clearFrame() {
        GLES20.glClearColor(RGBA.BLACK.r, RGBA.BLACK.g, RGBA.BLACK.b, RGBA.BLACK.a);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        swapBuffers();
    }

    public void destroy() {
        releaseTexture();
        eglWrapper.release();
    }

    @Override
    public int getExternalTexture() {
        return genTexture[0];
    }

    @Override
    public void updateViewPort(int width, int height) {
        if (width <= 0 || height <= 0) return;
        surfaceSizeChanged = true;
        surfaceWidth = width;
        surfaceHeight = height;
    }

    @Override
    public void swapBuffers() {
        eglWrapper.swapBuffers();
    }
}
