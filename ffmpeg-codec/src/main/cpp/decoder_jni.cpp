#include <jni.h>
#include <string>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include "decoder.h"

#define TAG "NativeFFmpegDecoder" // 自定义日志标签
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, TAG, __VA_ARGS__)

extern "C"
JNIEXPORT void JNICALL
Java_com_stewiechen_ffmpeg_codec_FFmpegDecoder_nativeStart(JNIEnv *env, jobject thiz, jstring path,
                                                           jobject surface) {
    const char *c_path = env->GetStringUTFChars(path, nullptr);
    ANativeWindow *nativeWindow = ANativeWindow_fromSurface(env, surface);

    auto *decoderListener = new DecoderListener;
    decoderListener->onOpen = [&nativeWindow](int width, int height) {
        LOGD("onOpen");
        ANativeWindow_setBuffersGeometry(nativeWindow, width, height,
                                         WINDOW_FORMAT_RGBA_8888);
    };

    decoderListener->onRGBConvert = [&nativeWindow](AVFrame *av_frame, int height) {
        LOGD("onRGBConvert");
        ANativeWindow_Buffer windowBuffer;
        if (ANativeWindow_lock(nativeWindow, &windowBuffer, nullptr) == 0) {
            uint8_t *dst = (uint8_t *) windowBuffer.bits;
            int dstStride = windowBuffer.stride * 4;
            uint8_t *src = av_frame->data[0];
            int srcStride = av_frame->linesize[0];
            for (int h = 0; h < height; h++) {
                memcpy(dst + h * dstStride, src + h * srcStride, srcStride);
            }
            ANativeWindow_unlockAndPost(nativeWindow);
        }
    };

    decoderListener->onStart = [&env, &thiz](int width, int height) {
        LOGD("onStart");
        jclass cls = env->GetObjectClass(thiz);
        jmethodID java_method_id = env->GetMethodID(cls, "onStart", "(II)V");
        env->CallVoidMethod(thiz, java_method_id, width, height);
    };

    decoderListener->onComplete = [&env, &thiz]() {
        LOGD("onComplete");
        jclass cls = env->GetObjectClass(thiz);
        jmethodID java_method_id = env->GetMethodID(cls, "onComplete", "()V");
        env->CallVoidMethod(thiz, java_method_id);
    };

    decoderListener->onDecode = [&env, &thiz](long frame_index) {
        LOGD("onDecode");
        jclass cls = env->GetObjectClass(thiz);
        jmethodID java_method_id = env->GetMethodID(cls, "onDecode", "(J)V");
        env->CallVoidMethod(thiz, java_method_id, frame_index);
    };

    auto decoder = new Decoder;
    decoder->setListener(decoderListener);
    decoder->startDecode(c_path);

    env->ReleaseStringUTFChars(path, c_path);
    ANativeWindow_release(nativeWindow);
}
