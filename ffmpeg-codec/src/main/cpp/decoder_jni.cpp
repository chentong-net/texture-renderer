#include <jni.h>
#include <string>
#include <thread>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include "decoder.h"

#define TAG "NativeFFmpegDecoder" // 自定义日志标签
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, TAG, __VA_ARGS__)

JavaVM* gJvm;
jobject surfaceRef;
jobject thizRef;

extern "C"
JNIEXPORT void JNICALL
Java_com_stewiechen_ffmpeg_codec_FFmpegDecoder_nativeStart(JNIEnv *env, jobject thiz, jstring path,
                                                           jobject surface) {
    const char *c_path = env->GetStringUTFChars(path, nullptr);

    surfaceRef = env->NewGlobalRef(surface);
    thizRef = env->NewGlobalRef(thiz);

    env->GetJavaVM(&gJvm);
    std::thread video_thread([&c_path]() {
        JNIEnv *env;
        gJvm->GetEnv((void**)&env, JNI_VERSION_1_6);
        gJvm->AttachCurrentThread(&env, nullptr);

        ANativeWindow *nativeWindow = ANativeWindow_fromSurface(env, surfaceRef);

        auto *decoderListener = new VideoDecodeListener;
        decoderListener->onVideoOpen = [&nativeWindow](int width, int height) {
            LOGD("onVideoOpen");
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

        decoderListener->onStart = [&env](int width, int height) {
            LOGD("onStart");
            jclass cls = env->GetObjectClass(thizRef);
            jmethodID java_method_id = env->GetMethodID(cls, "onStart", "(II)V");
            env->CallVoidMethod(thizRef, java_method_id, width, height);
        };

        decoderListener->onComplete = [&env]() {
            LOGD("onComplete");
            jclass cls = env->GetObjectClass(thizRef);
            jmethodID java_method_id = env->GetMethodID(cls, "onComplete", "()V");
            env->CallVoidMethod(thizRef, java_method_id);
        };

        decoderListener->onVideoFrame = [&env](long frame_index) {
            LOGD("onVideoFrame");
            jclass cls = env->GetObjectClass(thizRef);
            jmethodID java_method_id = env->GetMethodID(cls, "onDecode", "(J)V");
            env->CallVoidMethod(thizRef, java_method_id, frame_index);
        };

        auto decoder = new Decoder;
        decoder->setVideoDecodeListener(decoderListener);
        decoder->prepare(c_path);
        decoder->decodeVideo();
        ANativeWindow_release(nativeWindow);
    });

    std::thread audio_thread([&c_path]() {
        JNIEnv *env;
        gJvm->GetEnv((void**)&env, JNI_VERSION_1_6);
        gJvm->AttachCurrentThread(&env, nullptr);

        jmethodID write_method_id;
        jobject audio_track;

        auto *decoderListener = new AudioDecodeListener;
        decoderListener->onAudioOpen = [&env, &write_method_id, &audio_track](
                int out_sample_rate,
                int nb_channels) {
            jclass cls = env->GetObjectClass(thizRef);

            // 创建AudioTrack
            jmethodID create_audio_track_method_id = env->GetMethodID(cls, "createAudioTrack",
                                                                      "(II)Landroid/media/AudioTrack;");
            audio_track = env->CallObjectMethod(thizRef, create_audio_track_method_id,
                                                out_sample_rate, nb_channels);

            // 调用AudioTrack play方法
            jclass audio_track_cls = env->GetObjectClass(audio_track);
            jmethodID play_method_id = env->GetMethodID(audio_track_cls, "play", "()V");
            env->CallVoidMethod(audio_track, play_method_id);

            write_method_id = env->GetMethodID(audio_track_cls, "write", "([BII)I");
        };

        decoderListener->onAudioFrame = [&env, &audio_track, &write_method_id](uint8_t *out_buffer,
                                                                               int out_buffer_size) {
            // out_buffer缓冲区数据，转成byte数组
            // 创建一个数组，用来存放采样率
            jbyteArray array_audio_sample = env->NewByteArray(out_buffer_size);
            // 获取数组的指针，也是第一个元素的指针，通过指针来操作 jbyteArray
            jbyte *p_byte_audio_sample = env->GetByteArrayElements(array_audio_sample,
                                                                   nullptr);
            // 将 out_buffer 复制到 p_byte_audio_sample 中
            memcpy(p_byte_audio_sample, out_buffer, out_buffer_size);
            // 将 p_byte_audio_sample 中的数据同步到 array_audio_sample 中
            env->ReleaseByteArrayElements(array_audio_sample, p_byte_audio_sample, 0);

            // 调用 write 方法, AudioTrack.write PCM数据
            env->CallIntMethod(audio_track, write_method_id,
                               array_audio_sample, 0, out_buffer_size);

        };

        auto decoder = new Decoder;
        decoder->setAudioDecodeListener(decoderListener);
        decoder->prepare(c_path);
        decoder->decodeAudio();
    });

    audio_thread.join();
    video_thread.join();

    env->ReleaseStringUTFChars(path, c_path);
}
