// Host tests for the portable engine (no Android needed). From the repo root, run
// tools/run_engine_tests.sh (needs g++ with C++20).

#include <cmath>
#include <cstdio>
#include <functional>
#include <memory>
#include <numbers>
#include <vector>

#include "core/Engine.h"
#include "sequencer/Sequencer.h"

using namespace pocketpunch;

namespace {

int failures = 0;

void check(bool condition, const char* what) {
    if (!condition) {
        std::printf("FAIL: %s\n", what);
        ++failures;
    }
}

constexpr int32_t kRate = 48000;
constexpr int32_t kStepAt120 = 6000;  // 48000 * 60 / 120 / 4

/** Frames at which a sequencer starts its first [count] steps. */
std::vector<int32_t> stepStarts(Sequencer& sequencer, int count) {
    std::vector<int32_t> starts;
    int32_t now = 0;
    while (static_cast<int>(starts.size()) < count) {
        if (sequencer.framesUntilNextStep() == 0) {
            sequencer.takeDueStep();
            starts.push_back(now);
        }
        const int32_t chunk = sequencer.framesUntilNextStep();
        sequencer.advance(chunk);
        now += chunk;
    }
    return starts;
}

void stepsAreSixteenthNotes() {
    Sequencer sequencer;
    sequencer.prepare(kRate);
    sequencer.setTempo(120.0f);
    sequencer.setPlaying(true);
    check(stepStarts(sequencer, 4) == std::vector<int32_t>{0, 6000, 12000, 18000},
          "steps at 120 bpm are 6000 frames apart");
}

void fullSwingDelaysOffBeatsByHalfAStep() {
    Sequencer sequencer;
    sequencer.prepare(kRate);
    sequencer.setTempo(120.0f);
    sequencer.setSwing(1.0f);
    sequencer.setPlaying(true);
    check(stepStarts(sequencer, 4) == std::vector<int32_t>{0, 9000, 12000, 21000},
          "full swing moves every second step half a step later");
}

/** An engine with [sample] in slot 0 and [note] on step 1, rendered for [frames]. */
std::vector<float> renderPattern(std::vector<float> sample, TriggerParams note, int32_t frames,
                                 float* positionAfter = nullptr) {
    Engine engine;
    engine.prepare(kRate);
    auto audio = std::make_unique<Sample>();
    audio->frames = std::move(sample);
    audio->sampleRate = kRate;
    engine.setSample(0, std::move(audio));
    auto pattern = std::make_unique<PatternData>();
    pattern->steps[0].count = 1;
    pattern->steps[0].notes[0] = note;
    engine.setPattern(std::move(pattern));
    engine.setTempo(120.0f);
    engine.setPlaying(true);
    std::vector<float> out(static_cast<size_t>(frames));
    constexpr int32_t kBlock = 192;
    for (int32_t at = 0; at < frames; at += kBlock) {
        engine.render(out.data() + at, std::min(kBlock, frames - at));
    }
    if (positionAfter != nullptr) *positionAfter = engine.playingPosition();
    return out;
}

std::vector<float> ramp(int32_t length) {
    std::vector<float> frames(static_cast<size_t>(length));
    for (int32_t i = 0; i < length; ++i) frames[static_cast<size_t>(i)] = static_cast<float>(i) / length;
    return frames;
}

void retriggerRestartsTheSoundWithinTheStep() {
    TriggerParams note;
    note.retrigger = 2;
    const auto out = renderPattern(ramp(100000), note, kStepAt120);
    // A rising ramp: just before the second hit (frame 3000) it is high; once the
    // first hit has faded out, only the restarted ramp remains and it is low again.
    check(out[2990] > 0.02f, "first hit still rising before the retrigger");
    check(out[3300] < 0.01f, "second hit starts the sound again from the top");
}

void gateCutsTheNoteAfterItsSteps() {
    TriggerParams note;
    note.gateSteps = 1;
    std::vector<float> loud(100000, 0.5f);
    const auto out = renderPattern(loud, note, 7000);
    check(out[5000] > 0.4f, "gated note sounds during its step");
    check(out[6500] == 0.0f, "gated note is silent after one step");
}

void ungatedNotePlaysOn() {
    TriggerParams note;
    std::vector<float> loud(100000, 0.5f);
    const auto out = renderPattern(loud, note, 7000);
    check(out[6500] > 0.4f, "note without a gate keeps playing");
}

double rms(const std::vector<float>& signal, size_t from) {
    double sum = 0.0;
    for (size_t i = from; i < signal.size(); ++i) sum += signal[i] * signal[i];
    return std::sqrt(sum / static_cast<double>(signal.size() - from));
}

void lowPassAtTheLeftEndRemovesHighFrequencies() {
    std::vector<float> tone(20000);
    for (size_t i = 0; i < tone.size(); ++i) {
        tone[i] = 0.5f * static_cast<float>(std::sin(2.0 * std::numbers::pi * 8000.0 * i / kRate));
    }
    TriggerParams open;
    TriggerParams closed;
    closed.filter = 0.0f;
    const double openLevel = rms(renderPattern(tone, open, 4000), 1000);
    const double closedLevel = rms(renderPattern(tone, closed, 4000), 1000);
    check(openLevel > 0.3, "filter knob in the middle leaves the tone alone");
    check(closedLevel < openLevel * 0.01, "low-pass fully left silences an 8 kHz tone");
}

/** Two notes on step 1 from slot 0, with the given choke ids. */
std::vector<float> twoNotesOnOneSlot(int32_t chokeA, int32_t chokeB) {
    Engine engine;
    engine.prepare(kRate);
    auto audio = std::make_unique<Sample>();
    audio->frames.assign(100000, 0.25f);
    audio->sampleRate = kRate;
    engine.setSample(0, std::move(audio));
    auto pattern = std::make_unique<PatternData>();
    pattern->steps[0].count = 2;
    pattern->steps[0].notes[0].choke = chokeA;
    pattern->steps[0].notes[1].choke = chokeB;
    engine.setPattern(std::move(pattern));
    engine.setPlaying(true);
    std::vector<float> out(2000);
    engine.render(out.data(), 2000);
    return out;
}

void notesWithTheSameChokeCutEachOther() {
    const auto out = twoNotesOnOneSlot(-1, -1);  // both choke by slot
    check(std::fabs(out[1500] - 0.25f) < 0.01f, "a slot plays one note at a time by default");
}

void notesWithDifferentChokesLayer() {
    const auto out = twoNotesOnOneSlot(101, 102);
    check(std::fabs(out[1500] - 0.5f) < 0.01f, "sounds with their own choke ids play together");
}

void eightSoundsPlayAtOnce() {
    Engine engine;
    engine.prepare(kRate);
    auto audio = std::make_unique<Sample>();
    audio->frames.assign(100000, 0.1f);
    audio->sampleRate = kRate;
    engine.setSample(0, std::move(audio));
    auto pattern = std::make_unique<PatternData>();
    pattern->steps[0].count = kMaxNotesPerStep;
    for (int32_t i = 0; i < kMaxNotesPerStep; ++i) pattern->steps[0].notes[static_cast<size_t>(i)].choke = 100 + i;
    engine.setPattern(std::move(pattern));
    engine.setPlaying(true);
    std::vector<float> out(2000);
    engine.render(out.data(), 2000);
    check(std::fabs(out[1500] - 0.8f) < 0.01f, "eight layered notes all sound");
}

void playheadReportsProgressThroughTheStep() {
    float position = -2.0f;
    renderPattern(ramp(1000), TriggerParams{}, 3000, &position);
    check(std::fabs(position - 0.5f) < 0.05f, "halfway through step 1 reads 0.5");
}

}  // namespace

int main() {
    stepsAreSixteenthNotes();
    fullSwingDelaysOffBeatsByHalfAStep();
    retriggerRestartsTheSoundWithinTheStep();
    gateCutsTheNoteAfterItsSteps();
    ungatedNotePlaysOn();
    lowPassAtTheLeftEndRemovesHighFrequencies();
    playheadReportsProgressThroughTheStep();
    notesWithTheSameChokeCutEachOther();
    notesWithDifferentChokesLayer();
    eightSoundsPlayAtOnce();
    std::printf(failures == 0 ? "All engine tests passed\n" : "%d engine test(s) failed\n", failures);
    return failures == 0 ? 0 : 1;
}
