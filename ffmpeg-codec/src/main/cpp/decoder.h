#include <jni.h>
#include <string>
#include <iostream>
#include <android/native_window.h>
#include <android/native_window_jni.h>

extern "C" {
#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libavutil/imgutils.h>
#include <libswscale/swscale.h>
#include <libavutil/frame.h>
#include <libavutil/time.h>
};

#ifndef TEXTURE_RENDERER_DECODER_H
#define TEXTURE_RENDERER_DECODER_H

class Decoder {
private:
    const char *TAG = "Decoder";

    AVFormatContext *av_format_context = nullptr;
    const AVCodec *av_codec = nullptr;
    AVCodecContext *av_codec_context = nullptr;
    AVPacket *av_packet = nullptr;
    AVFrame *av_frame = nullptr;
    SwsContext *sws_context = nullptr;

    int64_t start_time = -1;

    JNIEnv *java_env;
    jobject java_thiz;

    jmethodID GetMethodID(const char *name, const char *sig);

public:
    void SetJNIEnv(JNIEnv *env, jobject thiz);
    void StartDecode(const char *path, ANativeWindow *nativeWindow);
};

#endif //TEXTURE_RENDERER_DECODER_H
