// Diagnostic adapter for user-initiated monitoring. Call on the stream owner thread,
// outside audio callbacks. Reads stream counters only, never PCM.
#include <oboe/AudioStream.h>
#include <cmath>
#include <optional>
struct StreamReading {
    int32_t inputDevice,outputDevice;
    std::optional<double> inputMs,outputMs;
    std::optional<int32_t> inputXruns,outputXruns;
    bool reopen;
};
static std::optional<double> estimate(oboe::AudioStream &s){
    auto latency=s.calculateLatencyMillis();
    if(!latency || !std::isfinite(latency.value()) || latency.value()<0)return std::nullopt;
    return latency.value();
}
static std::optional<int32_t> lost(oboe::AudioStream &s){
    auto n=s.getXRunCount();
    if(!n || n.value()<0)return std::nullopt;
    return n.value();
}
StreamReading sampleDuplex(oboe::AudioStream &mic,oboe::AudioStream &headset,const StreamReading *previous){
    StreamReading s{};
    s.inputDevice=mic.getDeviceId();s.outputDevice=headset.getDeviceId();
    s.reopen=mic.getState()==oboe::StreamState::Disconnected ||
             headset.getState()==oboe::StreamState::Disconnected ||
             (previous && (previous->inputDevice!=s.inputDevice||previous->outputDevice!=s.outputDevice));
    if(!s.reopen){
        s.inputMs=estimate(mic);s.outputMs=estimate(headset);
        s.inputXruns=lost(mic);s.outputXruns=lost(headset);
    }
    return s;
}
