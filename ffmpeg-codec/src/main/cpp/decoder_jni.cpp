#include <jni.h>
#include <string>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include "decoder.h"

extern "C"
JNIEXPORT void JNICALL
Java_com_stewiechen_ffmpeg_codec_FFmpegDecoder_nativeStart(JNIEnv *env, jobject thiz, jstring path,
                                                           jobject surface) {
    const char *c_path = env->GetStringUTFChars(path, nullptr);
    ANativeWindow *nativeWindow = ANativeWindow_fromSurface(env, surface);

    auto *decoderListener = new DecoderListener;
    decoderListener->onStart = [&env, &thiz](int width, int height) {
        jclass cls = env->GetObjectClass(thiz);
        jmethodID java_method_id = env->GetMethodID(cls, "onStart", "(II)V");
        env->CallVoidMethod(thiz, java_method_id, width, height);
    };

    decoderListener->onComplete = [&env, &thiz]() {
        jclass cls = env->GetObjectClass(thiz);
        jmethodID java_method_id = env->GetMethodID(cls, "onComplete", "()V");
        env->CallVoidMethod(thiz, java_method_id);
    };

    decoderListener->onDecode = [&env, &thiz](long frame_index) {
        jclass cls = env->GetObjectClass(thiz);
        jmethodID java_method_id = env->GetMethodID(cls, "onDecode", "(J)V");
        env->CallVoidMethod(thiz, java_method_id, frame_index);
    };

    auto decoder = new Decoder;
    decoder->setListener(decoderListener);
    decoder->startDecode(c_path, nativeWindow);

    env->ReleaseStringUTFChars(path, c_path);
    ANativeWindow_release(nativeWindow);
}
