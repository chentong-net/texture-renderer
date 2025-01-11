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
#include <libavutil/display.h>
#include <libswresample/swresample.h>
};

#ifndef TEXTURE_RENDERER_DECODER_H
#define TEXTURE_RENDERER_DECODER_H

class Decoder {
private:
    AVDictionary *options = nullptr;
    const char *data_source;
    VideoDecodeListener *video_decode_listener = nullptr;
    AudioDecodeListener *audio_decode_listener = nullptr;
    std::atomic<int64_t> audio_pts;
    bool stop_flag = false;

public:
    explicit Decoder(const char *path);
    void decodeVideo();
    void decodeAudio();
    void setVideoDecodeListener(VideoDecodeListener *listener);
    void setAudioDecodeListener(AudioDecodeListener *listener);
    void stop();
    void setOption(const char *key, const char *value);
};

#endif //TEXTURE_RENDERER_DECODER_H
