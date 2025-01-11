package com.stewiechen.texture.renderer.decoder;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;

import com.stewiechen.texture.renderer.IRenderer;
import com.stewiechen.texture.renderer.common.Constant;

public abstract class Decoder {

    private static final String TAG = "Decoder";

    protected static final int ROTATE_0 = 0;
    protected static final int ROTATE_90 = 90;
    protected static final int ROTATE_180 = 180;
    protected static final int ROTATE_270 = 270;

    public static class HandlerHolder {
        public HandlerThread thread;
        public Handler handler;

        public HandlerHolder(HandlerThread thread, Handler handler) {
            this.thread = thread;
            this.handler = handler;
        }
    }

    protected String dataSource;

    protected Surface surface;
    protected IRenderer renderer;

    protected final HandlerHolder renderThread = new HandlerHolder(null, null);
    protected final HandlerHolder decodeThread = new HandlerHolder(null, null);

    private boolean isLoop = false;

    protected boolean stopFlag = false;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private IDecoderListener decoderListener;

    public Decoder(Surface surface, IRenderer renderer) {
        this.surface = surface;
        this.renderer = renderer;
    }

    protected abstract void doStart(String path);

    public abstract void destroy();

    public void prepare(String path) {
        dataSource = path;
    }

    public void start() {
        if (dataSource == null) {
            return;
        }
        if (startThread()) {
            renderThread.handler.post(() -> {
                if (initRenderer()) {
                    doStart(dataSource);
                } else {
                    onFailed(Constant.Error.CREATE_RENDER, "create render error");
                }
            });
        } else {
            onFailed(Constant.Error.CREATE_THREAD, "create thread error");
        }
    }

    public void setDecoderListener(IDecoderListener decoderListener) {
        this.decoderListener = decoderListener;
    }

    public void setLoop(boolean isLoop) {
        this.isLoop = isLoop;
    }

    public boolean isLoop() {
        return isLoop;
    }

    public void stop() {
        stopFlag = true;
    }

    public void updateViewport(int width, int height) {
        if (renderer != null) {
            renderer.updateViewport(width, height);
        }
    }

    public void setAlpha(float alpha) {
        if (renderer != null) {
            renderer.setAlpha(alpha);
        }
    }

    public void setOption(String key, String value) {
    }

    protected boolean startThread() {
        Log.i(TAG, "start thread");
        return createThread(renderThread, "render_thread") &&
                createThread(decodeThread, "decode_thread");
    }

    protected boolean initRenderer() {
        if (!renderer.isAttach()) {
            renderer.attach(surface);
        }
        return renderer.isAttach();
    }

    protected void destroyThread() {
        if (renderThread.handler != null) {
            renderThread.handler.removeCallbacksAndMessages(null);
        }
        if (decodeThread.handler != null) {
            decodeThread.handler.removeCallbacksAndMessages(null);
        }
        renderThread.thread = quitSafely(renderThread.thread);
        Log.i(TAG, "destroy render thread");
        decodeThread.thread = quitSafely(decodeThread.thread);
        Log.i(TAG, "destroy video thread");
        renderThread.handler = null;
        decodeThread.handler = null;
    }

    protected void onStart(int width, int height) {
        Log.i(TAG, "onStart");
        if (decoderListener != null) {
            mainHandler.post(() -> decoderListener.onStart(width, height));
        }
    }

    protected void onStart(int width, int height, int rotate) {
        Log.i(TAG, "onStart");
        if (decoderListener != null) {
            // 画面是旋转的，想要正过来就要在反方向旋转相同角度
            renderer.setRotation(-rotate);
            switch (Math.abs(rotate)) {
                case ROTATE_180:
                case ROTATE_0: {
                    mainHandler.post(() -> decoderListener.onStart(width, height));
                    break;
                }
                case ROTATE_270:
                case ROTATE_90: {
                    mainHandler.post(() -> decoderListener.onStart(height, width));
                    break;
                }
            }
        }
    }

    protected void onDecode(long frameIndex) {
        Log.d(TAG, "onDecode");
        if (decoderListener != null) {
            mainHandler.post(() -> decoderListener.onDecode(frameIndex));
        }
    }

    protected void onRender() {
        Log.d(TAG, "onRender");
        if (decoderListener != null) {
            mainHandler.post(() -> decoderListener.onRender());
        }
    }

    protected void onComplete() {
        Log.i(TAG, "onComplete");
        if (decoderListener != null) {
            mainHandler.post(() -> decoderListener.onComplete());
        }
    }

    protected void onDestroy() {
        Log.i(TAG, "onDestroy");
        if (decoderListener != null) {
            mainHandler.post(() -> decoderListener.onDestroy());
        }
    }

    protected void onFailed(int errCode, String errMsg) {
        Log.e(TAG, "onFailed errCode=" + errCode + ", errMsg=" + errMsg);
        if (decoderListener != null) {
            mainHandler.post(() -> decoderListener.onFailed(errCode, errMsg));
        }
    }

    private static boolean createThread(HandlerHolder handlerHolder, String name) {
        try {
            if (handlerHolder.thread == null || !handlerHolder.thread.isAlive()) {
                handlerHolder.thread = new HandlerThread(name);
                handlerHolder.thread.start();
                handlerHolder.handler = new Handler(handlerHolder.thread.getLooper());
            }
            return true;
        } catch (OutOfMemoryError e) {
            Log.e(TAG, "create thread OOM", e);
        }
        return false;
    }

    private static HandlerThread quitSafely(HandlerThread thread) {
        if (thread != null) {
            thread.quitSafely();
        }
        return null;
    }
}
