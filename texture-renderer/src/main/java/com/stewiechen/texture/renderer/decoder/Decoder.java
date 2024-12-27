package com.stewiechen.texture.renderer.decoder;

import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;

import com.stewiechen.texture.renderer.IRenderer;
import com.stewiechen.texture.renderer.common.Constant;
import com.stewiechen.texture.renderer.impl.OESRenderer;


public abstract class Decoder {

    private static final String TAG = "AbsDecoder";

    public static class HandlerHolder {
        public HandlerThread thread;
        public Handler handler;

        public HandlerHolder(HandlerThread thread, Handler handler) {
            this.thread = thread;
            this.handler = handler;
        }
    }

    protected Surface surface;
    protected IRenderer render;

    protected final HandlerHolder renderThread = new HandlerHolder(null, null);
    protected final HandlerHolder decodeThread = new HandlerHolder(null, null);

    private int surfaceWidth = 0;
    private int surfaceHeight = 0;

    private boolean isLoop = false;

    protected boolean stopFlag = false;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private IDecoderListener decoderListener;

    public Decoder(Surface surface) {
        this.surface = surface;
    }

    protected abstract void doStart(String path);

    public abstract void destroy();

    public void start(String path) {
        if (startThread()) {
            renderThread.handler.post(() -> {
                if (initRender()) {
                    doStart(path);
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

    public void updateViewPort(int width, int height) {
        surfaceWidth = width;
        surfaceHeight = height;
        if (render != null) {
            render.updateViewPort(width, height);
        }
    }

    protected boolean startThread() {
        Log.i(TAG, "start thread");
        return createThread(renderThread, "render_thread") &&
                createThread(decodeThread, "decode_thread");
    }

    protected boolean initRender() {
        if (render == null) {
            Log.i(TAG, "init render");
            if (surface != null) {
                render = new OESRenderer(surface);
            }
        }
        return render != null;
    }

    protected void destroyThread() {
        Log.i(TAG, "destroy decode thread");
        if (renderThread.handler != null) {
            renderThread.handler.removeCallbacksAndMessages(null);
        }
        if (decodeThread.handler != null) {
            decodeThread.handler.removeCallbacksAndMessages(null);
        }
        renderThread.thread = quitSafely(renderThread.thread);
        decodeThread.thread = quitSafely(decodeThread.thread);
        renderThread.handler = null;
        decodeThread.handler = null;
    }

    protected void onStart(int width, int height) {
        Log.i(TAG, "onStart");
        if (decoderListener != null) {
            mainHandler.post(() -> decoderListener.onStart(width, height));
        }
    }

    protected void onRender(long frameIndex) {
        Log.d(TAG, "onRender");
        if (decoderListener != null) {
            mainHandler.post(() -> decoderListener.onRender(frameIndex));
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
                thread.quitSafely();
            } else {
                thread.quit();
            }
        }
        return null;
    }
}
