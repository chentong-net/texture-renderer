package com.stewiechen.texture.renderer;

public interface IRenderer {

    void setTexture(int textureId);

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
