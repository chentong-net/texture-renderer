package com.stewiechen.texture.renderer;

import android.view.Surface;

public interface IRenderer {

    void attach(Surface surface);

    boolean isAttach();

    default void setTexture(int textureId) {
    }

    default void inYUV(int width, int height, byte[] yData, byte[] uData, byte[] vData) {
    }

    void setAlpha(float alpha);

    void setRotation(int rotation);

    /**
     * 渲染上屏
     */
    void renderFrame();

    void clearFrame();

    /**
     * 显示区域大小变化
     */
    void updateViewport(int width, int height);

    void destroy();

    void swapBuffers();

    /**
     * 获取渲染器类型
     *
     * @return 0: OESRenderer 1: YUVRenderer
     */
    int getType();
}
