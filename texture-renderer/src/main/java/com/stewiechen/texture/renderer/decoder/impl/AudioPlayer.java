package com.stewiechen.texture.renderer.decoder.impl;

import android.media.*;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import com.stewiechen.texture.renderer.util.MediaUtils;

import java.nio.ByteBuffer;

class AudioPlayer {

    private static final String TAG = "AudioPlayer";

    private MediaExtractor extractor;
    private MediaCodec decoder;
    private AudioTrack audioTrack;
    private final HandlerHolder decodeThread = new HandlerHolder(null, null);
    private boolean isLoop;
    private boolean stopFlag = false;

    public static class HandlerHolder {
        public HandlerThread thread;
        public Handler handler;

        public HandlerHolder(HandlerThread thread, Handler handler) {
            this.thread = thread;
            this.handler = handler;
        }
    }

    public AudioPlayer(boolean isLoop) {
        this.isLoop = isLoop;
    }

    private boolean prepareThread() {
        return createThread(decodeThread, "anim_audio_thread");
    }

    public void start(String path) {
        stopFlag = false;
        if (!prepareThread()) return;
        decodeThread.handler.post(() -> {
            try {
                startPlay(path);
            } catch (Throwable e) {
                Log.e(TAG, "Audio exception=" + e, e);
                release();
            }
        });
    }

    public void setLoop(boolean loop) {
        isLoop = loop;
    }

    public void stop() {
        stopFlag = true;
    }

    private void startPlay(String path) {
        extractor = MediaUtils.getExtractor(path);
        int audioIndex = MediaUtils.selectAudioTrack(extractor);
        if (audioIndex < 0) {
            Log.e(TAG, "cannot find audio track");
            release();
            return;
        }
        extractor.selectTrack(audioIndex);
        MediaFormat format = extractor.getTrackFormat(audioIndex);
        String mime = format.getString(MediaFormat.KEY_MIME);
        Log.i(TAG, "audio mime=" + mime);
        if (!MediaUtils.checkSupportCodec(mime)) {
            Log.e(TAG, "mime=" + mime + " not support");
            release();
            return;
        }

        try {
            decoder = MediaCodec.createDecoderByType(mime);
            decoder.configure(format, null, null, 0);
            decoder.start();

            MediaCodec.BufferInfo bufferInfo = new MediaCodec.BufferInfo();
            int sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            int channelConfig = getChannelConfig(format.getInteger(MediaFormat.KEY_CHANNEL_COUNT));

            int bufferSize = AudioTrack.getMinBufferSize(sampleRate, channelConfig, AudioFormat.ENCODING_PCM_16BIT);
            audioTrack = new AudioTrack(AudioManager.STREAM_MUSIC, sampleRate, channelConfig, AudioFormat.ENCODING_PCM_16BIT, bufferSize, AudioTrack.MODE_STREAM);

            if (audioTrack.getState() != AudioTrack.STATE_INITIALIZED) {
                release();
                Log.e(TAG, "init audio track failure");
                return;
            }

            audioTrack.play();
            boolean isEOS = false;
            long timeOutUs = 1000L;

            while (!stopFlag) {
                if (!isEOS) {
                    int inputIndex = decoder.dequeueInputBuffer(timeOutUs);
                    if (inputIndex >= 0) {
                        ByteBuffer inputBuffer = decoder.getInputBuffer(inputIndex);
                        if (inputBuffer != null) {
                            inputBuffer.clear();
                            int sampleSize = extractor.readSampleData(inputBuffer, 0);
                            if (sampleSize < 0) {
                                isEOS = true;
                                decoder.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            } else {
                                decoder.queueInputBuffer(inputIndex, 0, sampleSize, 0, 0);
                                extractor.advance();
                            }
                        }
                    }
                }

                int outputIndex = decoder.dequeueOutputBuffer(bufferInfo, 0);
                if (outputIndex >= 0) {
                    ByteBuffer outputBuffer = decoder.getOutputBuffer(outputIndex);
                    if (outputBuffer != null) {
                        byte[] chunkPCM = new byte[bufferInfo.size];
                        outputBuffer.get(chunkPCM);
                        outputBuffer.clear();
                        audioTrack.write(chunkPCM, 0, bufferInfo.size);
                        decoder.releaseOutputBuffer(outputIndex, false);
                    }
                }

                if (isEOS && (bufferInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    if (isLoop) {
                        Log.d(TAG, "Reached EOS, looping -> playLoop");
                        extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                        decoder.flush();
                        isEOS = false;
                    } else {
                        Log.i(TAG, "decode finish");
                        release();
                        break;
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Exception during playback: " + e, e);
            release();
        } finally {
            release();
        }
    }

    private void release() {
        try {
            if (decoder != null) {
                decoder.stop();
                decoder.release();
                decoder = null;
            }
            if (extractor != null) {
                extractor.release();
                extractor = null;
            }
            if (audioTrack != null) {
                audioTrack.pause();
                audioTrack.flush();
                audioTrack.stop();
                audioTrack.release();
                audioTrack = null;
            }
            destroyThread();
        } catch (Throwable e) {
            Log.e(TAG, "release exception=" + e, e);
        }
    }

    private int getChannelConfig(int channelCount) {
        switch (channelCount) {
            case 1:
                return AudioFormat.CHANNEL_CONFIGURATION_MONO;
            case 2:
                return AudioFormat.CHANNEL_OUT_STEREO;
            case 3:
                return AudioFormat.CHANNEL_OUT_STEREO | AudioFormat.CHANNEL_OUT_FRONT_CENTER;
            case 4:
                return AudioFormat.CHANNEL_OUT_QUAD;
            case 5:
                return AudioFormat.CHANNEL_OUT_QUAD | AudioFormat.CHANNEL_OUT_FRONT_CENTER;
            case 6:
                return AudioFormat.CHANNEL_OUT_5POINT1;
            case 7:
                return AudioFormat.CHANNEL_OUT_5POINT1 | AudioFormat.CHANNEL_OUT_BACK_CENTER;
            default:
                throw new RuntimeException("Unsupported channel count: " + channelCount);
        }
    }

    private void destroyThread() {
        if (decodeThread.handler != null) {
            decodeThread.handler.removeCallbacksAndMessages(null);
        }
        decodeThread.thread = quitSafely(decodeThread.thread);
        Log.i(TAG, "destroy decode thread");
        decodeThread.handler = null;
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

