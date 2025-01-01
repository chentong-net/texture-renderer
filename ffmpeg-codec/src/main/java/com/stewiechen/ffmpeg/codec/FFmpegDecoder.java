package com.stewiechen.ffmpeg.codec;

import android.graphics.SurfaceTexture;
import android.opengl.GLES20;
import android.util.Log;
import android.view.Surface;

import com.stewiechen.texture.renderer.IRenderer;
import com.stewiechen.texture.renderer.common.Constant;
import com.stewiechen.texture.renderer.decoder.Decoder;

public class FFmpegDecoder extends Decoder implements SurfaceTexture.OnFrameAvailableListener {

    static {
        System.loadLibrary("ffmpeg-codec");
    }

    private static final String TAG = "FFmpegDecoder";

    private Surface outputSurface;
    private SurfaceTexture glSurfaceTexture;
    private final int[] genTexture = new int[1];

    private int videoWidth = 0;
    private int videoHeight = 0;

    private String videoPath;

    public FFmpegDecoder(Surface surface, IRenderer renderer) {
        super(surface, renderer);
    }

    public native void nativeStart(String path, Surface surface);

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    @Override
    protected void onFailed(int errCode, String errMsg) {
        super.onFailed(errCode, errMsg);
    }

    @Override
    protected void doStart(String path) {
        videoPath = path;
        startPlay(path);
    }

    @Override
    public void setLoop(boolean isLoop) {
        super.setLoop(isLoop);
    }

    @Override
    public void stop() {
        super.stop();
    }

    @Override
    public void onFrameAvailable(SurfaceTexture surfaceTexture) {
        if (stopFlag) return;
        Log.d(TAG, "onFrameAvailable");
        renderData();
        onRender();
    }

    private void renderData() {
        renderThread.handler.post(() -> {
            try {
                if (glSurfaceTexture != null) {
                    glSurfaceTexture.updateTexImage();
                    if (renderer != null) {
                        renderer.renderFrame();
                        renderer.swapBuffers();
                    }
                }
            } catch (Throwable e) {
                Log.e(TAG, "render exception: " + e.getMessage(), e);
            }
        });
    }

    private void startPlay(String path) {
        try {
            if (renderer != null) {
                GLES20.glGenTextures(genTexture.length, genTexture, 0);
                renderer.setTexture(genTexture[0]);
                glSurfaceTexture = new SurfaceTexture(genTexture[0]);
                glSurfaceTexture.setOnFrameAvailableListener(this);
                glSurfaceTexture.setDefaultBufferSize(videoWidth, videoHeight);
                renderer.clearFrame();
                glSurfaceTexture.updateTexImage();
            }

        } catch (Throwable e) {
            Log.e(TAG, "MediaExtractor exception: " + e.getMessage(), e);
            onFailed(Constant.Error.EXTRACTOR, e.getMessage());
            return;
        }

        try {
            decodeThread.handler.post(() -> {
                try {
                    startDecode(path, new Surface(glSurfaceTexture));
                } catch (Throwable e) {
                    Log.e(TAG, "MediaCodec exception e: " + e.getMessage(), e);
                    onFailed(Constant.Error.DECODE, "decode error: " + e.getMessage());
                }
            });
        } catch (Throwable e) {
            Log.e(TAG, "MediaCodec configure exception e: " + e.getMessage(), e);
            onFailed(Constant.Error.DECODE, "decode error: " + e.getMessage());
        }
    }

    private void startDecode(String path, Surface surface) {
        nativeStart(path, surface);
    }

    @Override
    protected void onComplete() {
        super.onComplete();
        release();
    }

    private void release() {
        renderThread.handler.post(() -> {
            if (renderer != null) renderer.clearFrame();
            try {
                Log.i(TAG, "release");
                if (glSurfaceTexture != null) {
                    glSurfaceTexture.release();
                    glSurfaceTexture = null;
                }
                if (outputSurface != null) {
                    outputSurface.release();
                    outputSurface = null;
                }
                if (renderer != null) renderer.destroy();
            } catch (Throwable e) {
                Log.e(TAG, "release e=" + e, e);
            }
            doDestroy();
        });
    }

    private void doDestroy() {
        Log.i(TAG, "doDestroy");
        renderThread.handler.post(() -> {
            if (renderer != null) {
                renderer.destroy();
                renderer = null;
            }
        });
        destroyThread();
        onDestroy();
    }

    @Override
    public void destroy() {
    }
}
