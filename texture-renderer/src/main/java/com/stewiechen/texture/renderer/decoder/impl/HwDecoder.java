package com.stewiechen.texture.renderer.decoder.impl;

import android.graphics.SurfaceTexture;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.opengl.GLES20;
import android.util.Log;
import android.view.Surface;

import com.stewiechen.texture.renderer.IRenderer;
import com.stewiechen.texture.renderer.common.Constant;
import com.stewiechen.texture.renderer.decoder.Decoder;
import com.stewiechen.texture.renderer.util.MediaUtils;

import java.nio.ByteBuffer;

public class HwDecoder extends Decoder implements SurfaceTexture.OnFrameAvailableListener {

    private static final String TAG = "HwDecoder";

    private Surface outputSurface;
    private SurfaceTexture glSurfaceTexture;
    private final MediaCodec.BufferInfo bufferInfo = new MediaCodec.BufferInfo();

    private int videoWidth = 0;
    private int videoHeight = 0;

    private final int[] genTexture = new int[1];

    private final SpeedController speedController = new SpeedController();
    private AudioPlayer audioPlayer;

    public HwDecoder(Surface surface, IRenderer renderer) {
        super(surface, renderer);
    }

    @Override
    protected void doStart(String path) {
        startPlay(path);
        audioPlayer = new AudioPlayer(isLoop());
        audioPlayer.start(path);
    }

    @Override
    public void setLoop(boolean isLoop) {
        super.setLoop(isLoop);
        if (audioPlayer != null) audioPlayer.setLoop(isLoop);
    }

    @Override
    public void stop() {
        super.stop();
        audioPlayer.stop();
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
        MediaExtractor mediaExtractor = null;
        MediaCodec mediaCodec = null;
        MediaFormat format = null;
        int trackIndex;

        try {
            mediaExtractor = MediaUtils.getExtractor(path);
            if (mediaExtractor == null) return;
            trackIndex = MediaUtils.getVideoTrack(mediaExtractor);
            if (trackIndex < 0) {
                throw new RuntimeException("no video track found");
            }
            mediaExtractor.selectTrack(trackIndex);
            format = mediaExtractor.getTrackFormat(trackIndex);

            if (MediaUtils.checkIsHevc(format)) {
                if (!MediaUtils.checkSupportCodec(MediaUtils.MIME_HEVC)) {
                    onFailed(Constant.Error.HEVC_NOT_SUPPORT, "hevc not support");
                    release(null, null);
                    return;
                }
            }

            videoWidth = format.getInteger(MediaFormat.KEY_WIDTH);
            videoHeight = format.getInteger(MediaFormat.KEY_HEIGHT);
            Log.i(TAG, "video size: " + videoWidth + " x " + videoHeight);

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
            release(mediaCodec, mediaExtractor);
            return;
        }

        try {
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime == null) mime = "";
            Log.i(TAG, "mime: " + mime);
            mediaCodec = MediaCodec.createDecoderByType(mime);

            outputSurface = new Surface(glSurfaceTexture);
            mediaCodec.configure(format, outputSurface, null, 0);

            mediaCodec.start();
            MediaCodec finalMediaCodec = mediaCodec;
            MediaExtractor finalExtractor = mediaExtractor;
            decodeThread.handler.post(() -> {
                try {
                    startDecode(finalExtractor, finalMediaCodec);
                } catch (Throwable e) {
                    Log.e(TAG, "MediaCodec exception e: " + e.getMessage(), e);
                    onFailed(Constant.Error.DECODE, "decode error: " + e.getMessage());
                    release(finalMediaCodec, finalExtractor);
                }
            });
        } catch (Throwable e) {
            Log.e(TAG, "MediaCodec configure exception e: " + e.getMessage(), e);
            onFailed(Constant.Error.DECODE, "decode error: " + e.getMessage());
            release(mediaCodec, mediaExtractor);
        }
    }

    private void startDecode(MediaExtractor extractor, MediaCodec mediaCodec) {
        final long timeoutUs = 10000L;
        long inputChunk = 0;
        boolean outputDone = false;
        boolean inputDone = false;
        long frameIndex = 0;

        while (!outputDone) {
            if (stopFlag) {
                Log.i(TAG, "stop decode");
                release(mediaCodec, extractor);
                return;
            }

            if (!inputDone) {
                int inputBufIndex = mediaCodec.dequeueInputBuffer(timeoutUs);
                if (inputBufIndex >= 0) {
                    ByteBuffer inputBuf = mediaCodec.getInputBuffer(inputBufIndex);
                    int chunkSize = extractor.readSampleData(inputBuf, 0);
                    if (chunkSize < 0) {
                        mediaCodec.queueInputBuffer(inputBufIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        inputDone = true;
                        Log.d(TAG, "decode EOS");
                    } else {
                        long presentationTimeUs = extractor.getSampleTime();
                        mediaCodec.queueInputBuffer(inputBufIndex, 0, chunkSize, presentationTimeUs, 0);
                        Log.d(TAG, "submitted frame " + inputChunk + " to dec, size=" + chunkSize);
                        inputChunk++;
                        extractor.advance();
                    }
                } else {
                    Log.d(TAG, "input buffer not available");
                }
            }

            int decoderStatus = mediaCodec.dequeueOutputBuffer(bufferInfo, timeoutUs);
            if (decoderStatus == MediaCodec.INFO_TRY_AGAIN_LATER) {
                Log.d(TAG, "no output from decoder available");
            } else if (decoderStatus == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED) {
                Log.d(TAG, "decoder output buffers changed");
            } else if (decoderStatus == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                MediaFormat outputFormat = mediaCodec.getOutputFormat();
                Log.i(TAG, "decoder output format changed: " + outputFormat);
            } else if (decoderStatus < 0) {
                throw new RuntimeException("unexpected result from decoder.dequeueOutputBuffer: " + decoderStatus);
            } else {
                if ((bufferInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    outputDone = true;
                }
                boolean doRender = !outputDone;
                if (doRender) {
                    // TODO: control rate
                    speedController.sync(bufferInfo.presentationTimeUs);
                }

                // 第二个参数
                // 是否将缓冲区的内容渲染到关联的 Surface
                // true: 将缓冲区渲染到 Surface
                // false: 不渲染，直接释放缓冲区
                // 典型场景：当 MediaCodec 配置了一个 Surface（通过 configure 方法）用于输出时
                mediaCodec.releaseOutputBuffer(decoderStatus, doRender);

                if (frameIndex == 0 && !isLoop()) {
                    onStart(videoWidth, videoHeight);
                }
                onDecode(frameIndex);

                frameIndex++;
                Log.d(TAG, "decode frame index: " + frameIndex);
                if (outputDone && isLoop()) {
                    Log.d(TAG, "reached EOD, looping");
                    extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                    inputDone = false;
                    outputDone = false;
                    mediaCodec.flush();
                    frameIndex = 0;
                    speedController.reset();
                }
                if (outputDone) {
                    release(mediaCodec, extractor);
                }
            }
        }
    }


    private void release(MediaCodec mediaCodec, MediaExtractor mediaExtractor) {
        renderThread.handler.post(() -> {
            if (renderer != null) renderer.clearFrame();
            try {
                Log.i(TAG, "release");
                if (mediaCodec != null) {
                    mediaCodec.stop();
                    mediaCodec.release();
                }
                if (mediaExtractor != null) mediaExtractor.release();
                if (glSurfaceTexture != null) {
                    glSurfaceTexture.release();
                    glSurfaceTexture = null;
                }
                if (outputSurface != null) {
                    outputSurface.release();
                    outputSurface = null;
                }
                speedController.reset();
                if (renderer != null) renderer.destroy();
            } catch (Throwable e) {
                Log.e(TAG, "release e=" + e, e);
            }
            onComplete();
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
    public void destroy() {}
}
