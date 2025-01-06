package com.stewiechen.texture.renderer;

import android.view.Surface;

public interface IRenderer {

    void attach(Surface surface);

    boolean isAttach();

    void setTexture(int textureId);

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
    void updateViewPort(int width, int height);

    void destroy();

    void swapBuffers();
}
