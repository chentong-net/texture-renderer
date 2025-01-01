#include "decoder.h"

void Decoder::SetJNIEnv(JNIEnv *env, jobject thiz) {
    this->java_env = env;
    this->java_thiz = thiz;
}

jmethodID Decoder::GetMethodID(const char *name, const char *sig) {
    jclass clazz = java_env->GetObjectClass(java_thiz);
    jmethodID java_method_id = java_env->GetMethodID(clazz, name, sig);
    return java_method_id;
}

void Decoder::StartDecode(const char *path, ANativeWindow *nativeWindow) {
    long frame_index = 0;

    // step1: alloc format context
    av_format_context = avformat_alloc_context();

    // step2: open input file
    avformat_open_input(&av_format_context, path, nullptr, nullptr);

    // step3: find video stream index
    avformat_find_stream_info(av_format_context, nullptr);
    int videoIndex = -1;
    for (int i = 0; i < av_format_context->nb_streams; i++) {
        if (av_format_context->streams[i]->codecpar->codec_type == AVMEDIA_TYPE_VIDEO) {
            videoIndex = i;
            break;
        }
    }

    // step4: find decoder and open
    auto codec_params = av_format_context->streams[videoIndex]->codecpar;
    av_codec = avcodec_find_decoder(codec_params->codec_id);
    av_codec_context = avcodec_alloc_context3(av_codec);
    avcodec_parameters_to_context(av_codec_context, codec_params);
    avcodec_open2(av_codec_context, av_codec, nullptr);

    // Prepare for rendering
    ANativeWindow *window = nativeWindow;
    ANativeWindow_setBuffersGeometry(window, av_codec_context->width, av_codec_context->height,
                                     WINDOW_FORMAT_RGBA_8888);

    // Android Surface only supports RGBA
    AVFrame *rgb_frame = av_frame_alloc(); // display on surface
    int num_bytes = av_image_get_buffer_size(AV_PIX_FMT_RGBA, av_codec_context->width,
                                             av_codec_context->height, 1);
    auto *buffer = (uint8_t *) av_malloc(num_bytes * sizeof(uint8_t));
    av_image_fill_arrays(rgb_frame->data, rgb_frame->linesize, buffer, AV_PIX_FMT_RGBA,
                         av_codec_context->width, av_codec_context->height, 1);

    // Create SwsContext for frame conversion
    sws_context = sws_getContext(
            av_codec_context->width, av_codec_context->height, av_codec_context->pix_fmt,
            av_codec_context->width, av_codec_context->height, AV_PIX_FMT_RGBA,
            SWS_BILINEAR, nullptr, nullptr, nullptr);

    av_frame = av_frame_alloc();
    av_packet = av_packet_alloc();

    // step5: loop decode
    jmethodID java_method_id;
    while (av_read_frame(av_format_context, av_packet) >= 0) {
        if (av_packet->stream_index == videoIndex) {
            avcodec_send_packet(av_codec_context, av_packet);
            while (avcodec_receive_frame(av_codec_context, av_frame) == 0) {
                java_method_id = this->GetMethodID("onDecode", "(J)V");
                java_env->CallVoidMethod(java_thiz, java_method_id, frame_index);
                if (frame_index == 0) {
                    java_method_id = this->GetMethodID("onStart", "(II)V");
                    java_env->CallVoidMethod(java_thiz, java_method_id, av_codec_context->width, av_codec_context->height);
                }
                frame_index++;
                // Convert frame to RGBA
                sws_scale(sws_context, av_frame->data, av_frame->linesize, 0,
                          av_codec_context->height, rgb_frame->data, rgb_frame->linesize);

                // Render to Surface
                ANativeWindow_Buffer windowBuffer;
                if (ANativeWindow_lock(window, &windowBuffer, nullptr) == 0) {
                    uint8_t *dst = (uint8_t *) windowBuffer.bits;
                    int dstStride = windowBuffer.stride * 4;
                    uint8_t *src = rgb_frame->data[0];
                    int srcStride = rgb_frame->linesize[0];

                    for (int h = 0; h < av_codec_context->height; h++) {
                        memcpy(dst + h * dstStride, src + h * srcStride, srcStride);
                    }
                    ANativeWindow_unlockAndPost(window);
                }
            }

            // TODO: sync
//            auto pts = rgb_frame->best_effort_timestamp;
//            // s -> us
//            pts = pts * av_q2d(av_format_context->streams[videoIndex]->time_base) * 1000 * 1000;
//            int64_t elapsedTime;
//            if (start_time < 0) {
//                start_time = av_gettime();
//                elapsedTime = 0;
//            } else {
//                elapsedTime = av_gettime() - start_time;
//            }
//
//            int64_t diff = pts - elapsedTime;
//            if (diff > 0) {
//                av_usleep(diff);
//            }
        }
        av_packet_unref(av_packet);
    }
    java_method_id = this->GetMethodID("onComplete", "()V");
    java_env->CallVoidMethod(java_thiz, java_method_id, frame_index);
}
