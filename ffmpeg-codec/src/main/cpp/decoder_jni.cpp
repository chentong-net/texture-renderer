#include <jni.h>
#include <string>
#include <thread>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include "decoder.h"

#define TAG "NativeFFmpegDecoder"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, TAG, __VA_ARGS__)

extern "C"
JNIEXPORT void JNICALL
Java_com_stewiechen_ffmpeg_codec_FFmpegDecoder_nativeStart(JNIEnv *env, jobject thiz, jstring path,
                                                           jobject surface) {
    const char *c_path = env->GetStringUTFChars(path, nullptr);

    jobject surfaceRef = env->NewGlobalRef(surface);
    jobject thizRef = env->NewGlobalRef(thiz);
    JavaVM *jvm;

    env->GetJavaVM(&jvm);
    auto decoder = new Decoder(c_path);
    jclass jc = env->GetObjectClass(thiz);
    jfieldID jf = env->GetFieldID(jc, "decoderPtr", "J");
    env->SetLongField(thiz, jf, (jlong) decoder);
    std::thread video_thread([&decoder, &surfaceRef, &thizRef, &jvm]() {
        JNIEnv *env;
        jvm->GetEnv((void **) &env, JNI_VERSION_1_6);
        jvm->AttachCurrentThread(&env, nullptr);

        ANativeWindow *nativeWindow = ANativeWindow_fromSurface(env, surfaceRef);

        auto *decoderListener = new VideoDecodeListener;
        decoderListener->onVideoOpen = [&nativeWindow](int width, int height) {
            LOGD("onVideoOpen");
            ANativeWindow_setBuffersGeometry(nativeWindow, width, height,
                                             WINDOW_FORMAT_RGBA_8888);
        };

        decoderListener->onVideoFrame = [&nativeWindow, &env, &thizRef](AVFrame *av_frame,
                                                                        int width, int height,
                                                                        AVPixelFormat pix_fmt,
                                                                        long frame_index,
                                                                        int rotate) {
            if (frame_index == 0) {
                LOGD("onStart");
                jclass cls = env->GetObjectClass(thizRef);
                jmethodID java_method_id = env->GetMethodID(cls, "onStart", "(III)V");
                env->CallVoidMethod(thizRef, java_method_id, width, height, rotate);
            }

            LOGD("onVideoFrame");
            SwsContext *sws_context;
            sws_context = sws_getContext(
                    width, height, pix_fmt,
                    width, height, AV_PIX_FMT_RGBA,
                    SWS_BILINEAR, nullptr, nullptr, nullptr);

            AVFrame *rgb_frame = av_frame_alloc();
            int num_bytes = av_image_get_buffer_size(AV_PIX_FMT_RGBA, width,
                                                     height, 1);
            auto *buffer = (uint8_t *) av_malloc(num_bytes * sizeof(uint8_t));
            av_image_fill_arrays(rgb_frame->data, rgb_frame->linesize, buffer, AV_PIX_FMT_RGBA,
                                 width, height, 1);

            sws_scale(sws_context, av_frame->data, av_frame->linesize, 0,
                      height, rgb_frame->data, rgb_frame->linesize);

            ANativeWindow_Buffer windowBuffer;
            if (ANativeWindow_lock(nativeWindow, &windowBuffer, nullptr) == 0) {
                auto *dst = (uint8_t *) windowBuffer.bits;
                int dstStride = windowBuffer.stride * 4;
                uint8_t *src = rgb_frame->data[0];
                int srcStride = rgb_frame->linesize[0];
                for (int h = 0; h < height; h++) {
                    memcpy(dst + h * dstStride, src + h * srcStride, srcStride);
                }
                ANativeWindow_unlockAndPost(nativeWindow);
            }
            av_frame_free(&rgb_frame);

            jclass cls = env->GetObjectClass(thizRef);
            jmethodID java_method_id = env->GetMethodID(cls, "onDecode", "(J)V");
            env->CallVoidMethod(thizRef, java_method_id, frame_index);
        };

        decoder->setVideoDecodeListener(decoderListener);
        decoder->decodeVideo();
        ANativeWindow_release(nativeWindow);
    });

    std::thread audio_thread([&decoder, &thizRef, &jvm]() {
        JNIEnv *env;
        jvm->GetEnv((void **) &env, JNI_VERSION_1_6);
        jvm->AttachCurrentThread(&env, nullptr);

        jmethodID write_method_id;
        jobject audio_track;

        auto *decoderListener = new AudioDecodeListener;
        decoderListener->onAudioOpen = [&env, &write_method_id, &audio_track, &thizRef](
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

        decoder->setAudioDecodeListener(decoderListener);
        decoder->decodeAudio();
    });

    audio_thread.join();
    video_thread.join();

    LOGD("onComplete");
    jclass cls = env->GetObjectClass(thiz);
    jmethodID java_method_id = env->GetMethodID(cls, "onComplete", "()V");
    env->CallVoidMethod(thiz, java_method_id);

    env->DeleteGlobalRef(surfaceRef);
    env->DeleteGlobalRef(thizRef);
    env->ReleaseStringUTFChars(path, c_path);
}

extern "C"
JNIEXPORT void JNICALL
Java_com_stewiechen_ffmpeg_codec_FFmpegDecoder_nativeStop(JNIEnv *env, jobject thiz,
                                                          jlong decoder_ptr) {
    if (decoder_ptr != 0) {
        auto decoder = (Decoder *) decoder_ptr;
        decoder->stop();
    }
}
