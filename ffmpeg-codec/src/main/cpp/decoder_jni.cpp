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

/**
 * process rgba to the surface
 */
void process_rgba(JNIEnv *env, jobject thizRef, ANativeWindow *nativeWindow, AVFrame *av_frame,
                  int width, int height, AVPixelFormat pix_fmt);

/**
 * process yuv to the renderer
 */
void process_yuv(JNIEnv *env, jobject thizRef, AVFrame *av_frame, int width, int height);

extern "C"
JNIEXPORT long JNICALL
Java_com_stewiechen_ffmpeg_codec_FFmpegDecoder_nativePrepare(JNIEnv *env, jobject thiz,
                                                             jstring path) {
    const char *c_path = env->GetStringUTFChars(path, nullptr);
    auto decoder = new Decoder(c_path);
    return (jlong) decoder;
}

extern "C"
JNIEXPORT void JNICALL
Java_com_stewiechen_ffmpeg_codec_FFmpegDecoder_nativeStart(JNIEnv *env, jobject thiz,
                                                           long decoder_ptr,
                                                           jobject surface, int data_type) {
    jobject surfaceRef = env->NewGlobalRef(surface);
    jobject thizRef = env->NewGlobalRef(thiz);
    JavaVM *jvm;

    env->GetJavaVM(&jvm);
    if (decoder_ptr == 0) {
        return;
    }
    auto decoder = (Decoder *) decoder_ptr;
    std::thread video_thread([&decoder, &surfaceRef, &thizRef, &jvm, &data_type]() {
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

        decoderListener->onVideoFrame = [&nativeWindow, &env, &thizRef, &data_type](
                AVFrame *av_frame,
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
            switch (data_type) {
                case 0:
                    // process_rgba
                    process_rgba(env, thizRef, nativeWindow, av_frame, width, height, pix_fmt);
                    break;
                case 1:
                    // process_yuv
                    process_yuv(env, thizRef, av_frame, width, height);
                    break;
                default:
                    return;
            }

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
}

extern "C"
JNIEXPORT void JNICALL
Java_com_stewiechen_ffmpeg_codec_FFmpegDecoder_nativeSetOption(JNIEnv *env, jobject thiz,
                                                               long decoder_ptr, jstring key,
                                                               jstring value) {
    if (decoder_ptr != 0) {
        auto decoder = (Decoder *) decoder_ptr;
        const char *c_key = env->GetStringUTFChars(key, nullptr);
        const char *c_value = env->GetStringUTFChars(value, nullptr);
        decoder->setOption(c_key, c_value);
    }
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

void process_rgba(JNIEnv *env, jobject thizRef, ANativeWindow *nativeWindow, AVFrame *av_frame,
                  int width, int height, AVPixelFormat pix_fmt) {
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
}

void process_yuv(JNIEnv *env, jobject thizRef, AVFrame *av_frame, int width, int height) {
    // 计算Y、U、V数据的大小
    int y_size = width * height;
    int uv_size = y_size / 4; // U和V的大小通常是Y的 1/4

    // 创建Y、U、V的jbyteArray
    jbyteArray yData = env->NewByteArray(y_size);
    jbyteArray uData = env->NewByteArray(uv_size);
    jbyteArray vData = env->NewByteArray(uv_size);

    if (yData == nullptr || uData == nullptr || vData == nullptr) {
        LOGD("failed to allocate Y/U/V arrays");
        return;
    }

    // 将Y数据拷贝到jbyteArray
    jbyte *y_buffer = env->GetByteArrayElements(yData, nullptr);
    if (y_buffer != nullptr) {
        for (int i = 0; i < height; i++) {
            memcpy(y_buffer + i * width, av_frame->data[0] + i * av_frame->linesize[0], width);
        }
        env->ReleaseByteArrayElements(yData, y_buffer, 0);
    } else {
        LOGD("failed to copy Y buffer");
    }

    // 将U数据拷贝到jbyteArray
    jbyte *u_buffer = env->GetByteArrayElements(uData, nullptr);
    if (u_buffer != nullptr) {
        for (int i = 0; i < height / 2; i++) {
            memcpy(u_buffer + i * width / 2, av_frame->data[1] + i * av_frame->linesize[1],
                   width / 2);
        }
        env->ReleaseByteArrayElements(uData, u_buffer, 0);
    } else {
        LOGD("failed to copy U buffer");
    }

    // 将V数据拷贝到jbyteArray
    jbyte *v_buffer = env->GetByteArrayElements(vData, nullptr);
    if (v_buffer != nullptr) {
        for (int i = 0; i < height / 2; i++) {
            memcpy(v_buffer + i * width / 2, av_frame->data[2] + i * av_frame->linesize[2],
                   width / 2);
        }
        env->ReleaseByteArrayElements(vData, v_buffer, 0);
    } else {
        LOGD("failed to copy V buffer");
    }

    jclass cls = env->GetObjectClass(thizRef);
    jmethodID java_method_id = env->GetMethodID(cls, "onYUVData", "(II[B[B[B)V");
    env->CallVoidMethod(thizRef, java_method_id, width, height, yData, uData, vData);

    // 释放局部引用
    env->DeleteLocalRef(yData);
    env->DeleteLocalRef(uData);
    env->DeleteLocalRef(vData);
}
