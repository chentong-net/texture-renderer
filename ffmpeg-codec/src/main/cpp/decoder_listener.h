#include <functional>

#ifndef TEXTURE_RENDERER_DECODER_LISTENER_H
#define TEXTURE_RENDERER_DECODER_LISTENER_H

class DecoderListener {
public:
    std::function<void(int, int)> onStart = [](int, int) {};
    std::function<void(long)> onDecode = [](long) {};
    std::function<void()> onComplete = []() {};
};

#endif //TEXTURE_RENDERER_DECODER_LISTENER_H
