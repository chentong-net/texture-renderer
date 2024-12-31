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

    Decoder decoder;
    decoder.SetJNIEnv(env, thiz);
    decoder.StartDecode(c_path, nativeWindow);

    env->ReleaseStringUTFChars(path, c_path);
    ANativeWindow_release(nativeWindow);
}
