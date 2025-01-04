#include <jni.h>
#include <string>
#include <iostream>
#include "decoder_listener.h"

extern "C" {
#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libavutil/imgutils.h>
#include <libswscale/swscale.h>
#include <libavutil/frame.h>
#include <libavutil/time.h>
#include <libavutil/opt.h>
#include <libswresample/swresample.h>
};

#ifndef TEXTURE_RENDERER_DECODER_H
#define TEXTURE_RENDERER_DECODER_H

class Decoder {
private:
    const char *TAG = "Decoder";

    AVFormatContext *av_format_context = nullptr;
    const AVCodec *video_codec = nullptr;
    AVCodecContext *video_codec_context = nullptr;
    const AVCodec *audio_codec = nullptr;
    AVCodecContext *audio_codec_context = nullptr;
    SwsContext *sws_context = nullptr;
    SwrContext *swr_context = nullptr;

    VideoDecodeListener *video_decode_listener;
    AudioDecodeListener *audio_decode_listener;

public:
    void prepare(const char *path);
    void decodeVideo();
    void decodeAudio();
    void setVideoDecodeListener(VideoDecodeListener *listener);
    void setAudioDecodeListener(AudioDecodeListener *listener);
};

#endif //TEXTURE_RENDERER_DECODER_H
