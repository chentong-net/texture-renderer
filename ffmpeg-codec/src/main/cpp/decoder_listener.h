#include <functional>

extern "C" {
#include <libavformat/avformat.h>
};

#ifndef TEXTURE_RENDERER_DECODER_LISTENER_H
#define TEXTURE_RENDERER_DECODER_LISTENER_H

class VideoDecodeListener {
public:
    std::function<void(int, int)> onVideoOpen = [](int, int) {};
    std::function<void(int, int)> onStart = [](int, int) {};
    std::function<void(long)> onVideoFrame = [](long) {};
    std::function<void(AVFrame *, int)> onRGBConvert = [](AVFrame *, int) {};
    std::function<void()> onComplete = []() {};
};

class AudioDecodeListener {
public:
    std::function<void(int, int)> onAudioOpen = [](int, int) {};
    std::function<void(uint8_t *, int)> onAudioFrame = [](uint8_t *, int) {};
};

#endif //TEXTURE_RENDERER_DECODER_LISTENER_H
