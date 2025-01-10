package com.stewiechen.texture.renderer.impl.oes;

import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.view.Surface;

import com.stewiechen.texture.renderer.IRenderer;
import com.stewiechen.texture.renderer.common.GlFloatArray;
import com.stewiechen.texture.renderer.common.Logger;
import com.stewiechen.texture.renderer.common.Point2D;
import com.stewiechen.texture.renderer.common.RGBA;
import com.stewiechen.texture.renderer.wrapper.EGLWrapper;
import com.stewiechen.texture.renderer.wrapper.GLProgramWrapper;

public class OESRenderer implements IRenderer {

    private static final String TAG = "OESRenderer";

    private static final int RENDERER_TYPE = 0;

    private boolean isAttach = false;

    private final GlFloatArray vertexArray = new GlFloatArray();
    private final GlFloatArray rgbArray = new GlFloatArray();
    private boolean surfaceSizeChanged = false;
    private int surfaceWidth = 0;
    private int surfaceHeight = 0;
    private final EGLWrapper eglWrapper = new EGLWrapper();
    private int shaderProgram = 0;
    private int textureId = -1;
    private int uTextureLocation = 0;
    private int aPositionLocation = 0;
    private int aTextureRgbLocation = 0;
    private int uAlphaLocation = 0;

    private float alpha = 1.0f;
    private int rotation = 0;

    @Override
    public void attach(Surface surface) {
        eglWrapper.attach(surface);
        isAttach = true;
    }

    @Override
    public boolean isAttach() {
        return isAttach;
    }

    /**
     * 初始化渲染环境，获取shader字段，创建绑定纹理
     */
    public void setTexture(int textureId) {
        Logger.d(TAG, "texture: %d", textureId);
        this.textureId = textureId;

        shaderProgram = GLProgramWrapper.createProgram(OESShader.VERTEX_SHADER, OESShader.FRAGMENT_SHADER);

        // 获取 Uniform 和 Attribute 变量的位置
        uTextureLocation = GLES20.glGetUniformLocation(shaderProgram, "texture");
        aPositionLocation = GLES20.glGetAttribLocation(shaderProgram, "vPosition");
        aTextureRgbLocation = GLES20.glGetAttribLocation(shaderProgram, "vTexCoordinateRgb");
        uAlphaLocation = GLES20.glGetUniformLocation(shaderProgram, "alpha");

        // 生成纹理
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);

        // 启用混合
        GLES20.glEnable(GLES20.GL_BLEND);
        // 设置混合函数，源颜色乘以源alpha，目标颜色乘以1减去源alpha
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);

        // 设置纹理参数
        GLES20.glTexParameterf(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
        GLES20.glTexParameterf(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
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

    public void releaseTexture() {
        GLES20.glDeleteTextures(1, new int[]{textureId}, 0);
    }

    private void draw() {
        vertexArray.setArray(OESShader.VERTEX_COORDINATE);
        rgbArray.setArray(textureCoordinate());

        GLES20.glUseProgram(shaderProgram);
        // 设置顶点坐标
        vertexArray.setVertexAttribPointer(aPositionLocation);
        // 绑定纹理
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
        GLES20.glUniform1i(uTextureLocation, 0);

        // 设置纹理坐标
        // rgb 通道坐标
        rgbArray.setVertexAttribPointer(aTextureRgbLocation);

        GLES20.glUniform1f(uAlphaLocation, alpha);

        // draw
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }

    @Override
    public void renderFrame() {
        // 设置清屏颜色为黑色
        GLES20.glClearColor(RGBA.BLACK.r(), RGBA.BLACK.g(), RGBA.BLACK.b(), RGBA.BLACK.a());

        // 清除颜色缓冲区，准备绘制新的帧
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);

        // 如果大小发生变化且宽高有效
        if (surfaceSizeChanged && surfaceWidth > 0 && surfaceHeight > 0) {
            // 标记大小变化已处理
            surfaceSizeChanged = false;

            // 设置视口为新的宽度和高度
            GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight);
            Logger.d(TAG, "viewport: %dx%d", surfaceWidth, surfaceHeight);
        }

        // 执行绘制操作
        draw();
    }

    @Override
    public void clearFrame() {
        Logger.d(TAG, "clear frame");
        GLES20.glClearColor(RGBA.BLACK.r(), RGBA.BLACK.g(), RGBA.BLACK.b(), RGBA.BLACK.a());
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        swapBuffers();
    }

    public void destroy() {
        releaseTexture();
        eglWrapper.release();
    }

    @Override
    public void updateViewport(int width, int height) {
        if (width <= 0 || height <= 0) return;
        surfaceSizeChanged = true;
        surfaceWidth = width;
        surfaceHeight = height;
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
}
