package com.stewiechen.texture.renderer.decoder;

public interface IDecoderListener {
    default void onStart(int width, int height) {}

    default void onDecode(long frameIndex) {}

    default void onRender() {}

    default void onComplete() {}

    default void onDestroy() {}

    default void onFailed(int errCode, String errMsg) {}
}
