package com.stewiechen.ffmpeg.codec;

import android.graphics.SurfaceTexture;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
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

    private long decoderPtr = 0;

    public FFmpegDecoder(Surface surface, IRenderer renderer) {
        super(surface, renderer);
    }

    private native long nativePrepare(String path);

    private native void nativeStart(long decoderPtr, Surface surface, int dataType);

    private native void nativeSetOption(long decoderPtr, String key, String value);

    private native void nativeStop(long decoderPtr);

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    @Override
    protected void onFailed(int errCode, String errMsg) {
        super.onFailed(errCode, errMsg);
    }

    @Override
    public void prepare(String path) {
        super.prepare(path);
        decoderPtr = nativePrepare(path);
    }

    @Override
    protected void doStart(String path) {
        stopFlag = false;
        startPlay(path);
    }

    @Override
    public void setLoop(boolean isLoop) {
        super.setLoop(isLoop);
    }

    @Override
    public void stop() {
        super.stop();
        nativeStop(decoderPtr);
    }

    @Override
    public void setOption(String key, String value) {
        super.setOption(key, value);
        nativeSetOption(decoderPtr, key, value);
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
        if (renderer != null) {
            GLES20.glGenTextures(genTexture.length, genTexture, 0);
            renderer.setTexture(genTexture[0]);
            glSurfaceTexture = new SurfaceTexture(genTexture[0]);
            glSurfaceTexture.setOnFrameAvailableListener(this);
            renderer.clearFrame();
            glSurfaceTexture.updateTexImage();
        }

        decodeThread.handler.post(() -> {
            try {
                startDecode(new Surface(glSurfaceTexture));
            } catch (Throwable e) {
                Log.e(TAG, "Codec exception e: " + e.getMessage(), e);
                onFailed(Constant.Error.DECODE, "decode error: " + e.getMessage());
            }
        });
    }

    private void startDecode(Surface surface) {
        nativeStart(decoderPtr, surface, renderer.getType());
    }

    /**
     * 创建一个 AudioTrack ，用于播放
     *
     * @param sampleRateInHz 采样率
     * @param nb_channels    声道个数
     */
    private AudioTrack createAudioTrack(int sampleRateInHz, int nb_channels) {
        // 固定格式的音频码流
        // 采样率
        // 采样率格式
        int audioEncoding = AudioFormat.ENCODING_PCM_16BIT;
        // 声道布局
        int channelConfig;
        // 根据声道个数，确定声道布局
        if (nb_channels == 1) {
            channelConfig = android.media.AudioFormat.CHANNEL_OUT_MONO;
        } else if (nb_channels == 2) {
            channelConfig = android.media.AudioFormat.CHANNEL_OUT_STEREO;
        } else {
            channelConfig = android.media.AudioFormat.CHANNEL_OUT_STEREO;
        }

        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setLegacyStreamType(AudioManager.STREAM_MUSIC)
                .build();
        AudioFormat audioFormat = new AudioFormat.Builder()
                .setSampleRate(sampleRateInHz)
                .setEncoding(audioEncoding)
                .setChannelMask(channelConfig)
                .build();

        int bufferSizeInBytes = AudioTrack.getMinBufferSize(sampleRateInHz, channelConfig, audioEncoding);

        return new AudioTrack(audioAttributes, audioFormat, bufferSizeInBytes,
                AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE);
    }

    private void onYUVData(int width, int height, byte[] yData, byte[] uData, byte[] vData) {
        renderThread.handler.post(() -> {
            renderer.inYUV(width, height, yData, uData, vData);
            renderer.renderFrame();
            renderer.swapBuffers();
        });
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
        stopFlag = true;
        decoderPtr = 0;
        nativeStop(decoderPtr);
    }
}
