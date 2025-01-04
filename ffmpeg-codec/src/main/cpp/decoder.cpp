#include "decoder.h"

#define DEFAULT_NB_CHANNELS 2

void Decoder::setVideoDecodeListener(VideoDecodeListener *listener) {
    video_decode_listener = listener;
}

void Decoder::setAudioDecodeListener(AudioDecodeListener *listener) {
    audio_decode_listener = listener;
}

Decoder::Decoder(const char *path) {
    data_source = path;
    std::atomic_init(&audio_pts, 0);
}

void Decoder::decodeVideo() {
    long frame_index = 0;
    int64_t start_time = -1;

    AVFormatContext *av_format_context;
    // step1: alloc format context
    av_format_context = avformat_alloc_context();

    // step2: open input file
    avformat_open_input(&av_format_context, data_source, nullptr, nullptr);

    // step3: find video stream index
    avformat_find_stream_info(av_format_context, nullptr);

    int video_index = -1;
    for (int i = 0; i < av_format_context->nb_streams; i++) {
        if (av_format_context->streams[i]->codecpar->codec_type == AVMEDIA_TYPE_VIDEO) {
            video_index = i;
            break;
        }
    }

    const AVCodec *av_codec;
    AVCodecContext *av_codec_context;
    // step4: find decoder and open
    auto video_codec_params = av_format_context->streams[video_index]->codecpar;
    av_codec = avcodec_find_decoder(video_codec_params->codec_id);
    av_codec_context = avcodec_alloc_context3(av_codec);
    avcodec_parameters_to_context(av_codec_context, video_codec_params);
    avcodec_open2(av_codec_context, av_codec, nullptr);

    // Prepare for rendering
    if (video_decode_listener) {
        video_decode_listener->onVideoOpen(av_codec_context->width, av_codec_context->height);
    }

    // Android Surface only supports RGBA
    AVFrame *rgb_frame = av_frame_alloc(); // display on surface
    int num_bytes = av_image_get_buffer_size(AV_PIX_FMT_RGBA, av_codec_context->width,
                                             av_codec_context->height, 1);
    auto *buffer = (uint8_t *) av_malloc(num_bytes * sizeof(uint8_t));
    av_image_fill_arrays(rgb_frame->data, rgb_frame->linesize, buffer, AV_PIX_FMT_RGBA,
                         av_codec_context->width, av_codec_context->height, 1);

    // Create SwsContext for frame conversion
    SwsContext *sws_context;
    sws_context = sws_getContext(
            av_codec_context->width, av_codec_context->height, av_codec_context->pix_fmt,
            av_codec_context->width, av_codec_context->height, AV_PIX_FMT_RGBA,
            SWS_BILINEAR, nullptr, nullptr, nullptr);

    AVFrame *av_frame = av_frame_alloc();
    AVPacket *av_packet = av_packet_alloc();

    // step5: loop decode
    while (av_read_frame(av_format_context, av_packet) >= 0) {
        if (av_packet->stream_index == video_index) {
            avcodec_send_packet(av_codec_context, av_packet);
            while (avcodec_receive_frame(av_codec_context, av_frame) == 0) {
                if (video_decode_listener) {
                    video_decode_listener->onVideoFrame(frame_index);
                    if (frame_index == 0) {
                        video_decode_listener->onStart(av_codec_context->width,
                                                       av_codec_context->height);
                    }
                }
                frame_index++;
                // Convert frame to RGBA
                sws_scale(sws_context, av_frame->data, av_frame->linesize, 0,
                          av_codec_context->height, rgb_frame->data, rgb_frame->linesize);

                // Render to Surface
                if (video_decode_listener) {
                    video_decode_listener->onRGBConvert(rgb_frame, av_codec_context->height);
                }

                // 获取视频帧的时间戳
                int64_t pts = av_frame->best_effort_timestamp;
                pts = pts * av_q2d(av_format_context->streams[video_index]->time_base) * 1000 * 1000;

                // 获取音频的时间戳
                int64_t audio_pts_value = audio_pts.load();

                // 计算视频帧与音频的时间差
                int64_t diff = pts - audio_pts_value;

                // 如果视频帧比音频快，延迟显示
                if (diff > 0) {
                    av_usleep(diff);
                } else if (diff < 0) { // 如果视频帧比音频慢，丢弃或加速显示
                    continue;
                }
            }
        }
        av_packet_unref(av_packet);
    }
    if (video_decode_listener) {
        video_decode_listener->onComplete();
    }
}

void Decoder::decodeAudio() {
    long start_time = -1;

    AVFormatContext *av_format_context;
    // step1: alloc format context
    av_format_context = avformat_alloc_context();

    // step2: open input file
    avformat_open_input(&av_format_context, data_source, nullptr, nullptr);

    // step3: find video stream index
    avformat_find_stream_info(av_format_context, nullptr);

    int audio_index = -1;
    for (int i = 0; i < av_format_context->nb_streams; i++) {
        if (av_format_context->streams[i]->codecpar->codec_type == AVMEDIA_TYPE_AUDIO) {
            audio_index = i;
            break;
        }
    }

    const AVCodec *av_codec;
    AVCodecContext *av_codec_context;
    // step4: find decoder and open
    auto audio_codec_params = av_format_context->streams[audio_index]->codecpar;
    av_codec = avcodec_find_decoder(audio_codec_params->codec_id);
    av_codec_context = avcodec_alloc_context3(av_codec);
    avcodec_parameters_to_context(av_codec_context, audio_codec_params);
    avcodec_open2(av_codec_context, av_codec, nullptr);

    // Prepare for rendering
    AVFrame *av_frame = av_frame_alloc();
    AVPacket *av_packet = av_packet_alloc();

    // frame -> 16bit 44100 PCM 统一音频采样格式与采样率
    SwrContext *swr_context;
    swr_context = swr_alloc();
    // 重采样设置参数
    // 输入采样率格式
    enum AVSampleFormat in_sample_fmt = av_codec_context->sample_fmt;
    // 输出采样率格式16bit PCM
    enum AVSampleFormat out_sample_fmt = AV_SAMPLE_FMT_S16;
    // 输入采样率
    int in_sample_rate = av_codec_context->sample_rate;
    // 输出采样率
    int out_sample_rate = av_codec_context->sample_rate;
    // 获取输入的声道布局
    // 根据声道个数获取默认的声道布局（2个声道，默认立体声）
    // av_get_default_channel_layout(pCodeCtx->channels);
    AVChannelLayout in_ch_layout = av_codec_context->ch_layout;
    // 输出的声道布局
    AVChannelLayout out_ch_layout;
    av_channel_layout_default(&out_ch_layout, DEFAULT_NB_CHANNELS);

    swr_alloc_set_opts2(&swr_context,
                        &out_ch_layout, out_sample_fmt, out_sample_rate,
                        &in_ch_layout, in_sample_fmt, in_sample_rate,
                        0, nullptr);
    swr_init(swr_context);
    if (audio_decode_listener) {
        audio_decode_listener->onAudioOpen(out_sample_rate, DEFAULT_NB_CHANNELS);
    }

    // step5: loop decode
    while (av_read_frame(av_format_context, av_packet) >= 0) {
        if (av_packet->stream_index == audio_index) {
            avcodec_send_packet(av_codec_context, av_packet);
            while (avcodec_receive_frame(av_codec_context, av_frame) == 0) {
                int out_buffer_size = av_samples_get_buffer_size(nullptr, DEFAULT_NB_CHANNELS, av_frame->nb_samples, out_sample_fmt, 1);
                uint8_t *out_buffer = (uint8_t *) av_malloc(out_buffer_size);
                swr_convert(swr_context, &out_buffer, av_frame->nb_samples, av_frame->data, av_frame->nb_samples);

                // 更新音频的时间戳
                int64_t pts = av_frame->best_effort_timestamp;
                pts = pts * av_q2d(av_format_context->streams[audio_index]->time_base) * 1000 * 1000;
                audio_pts.store(pts);

                if (audio_decode_listener) {
                    audio_decode_listener->onAudioFrame(out_buffer, out_buffer_size);
                }
            }
        }
        av_packet_unref(av_packet);
    }
}
