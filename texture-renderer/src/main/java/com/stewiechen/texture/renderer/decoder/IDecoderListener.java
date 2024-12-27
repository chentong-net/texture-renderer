package com.stewiechen.texture.renderer.decoder;

public interface IDecoderListener {
    default void onStart(int width, int height) {}

    default void onRender(long frameIndex) {}

    default void onComplete() {}

    default void onDestroy() {}

    default void onFailed(int errCode, String errMsg) {}
}
