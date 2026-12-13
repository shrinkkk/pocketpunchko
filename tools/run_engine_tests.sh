#!/usr/bin/env bash
# Builds and runs the engine's host tests. Run from the repository root.
set -euo pipefail
CPP=engine/src/main/cpp
OUT="${TMPDIR:-/tmp}/pocketpunch_engine_tests"
g++ -std=c++20 -O1 -Wall -Wextra -fno-exceptions -I "$CPP" \
    engine/src/test/cpp/EngineTests.cpp "$CPP"/core/Engine.cpp "$CPP"/dsp/*.cpp "$CPP"/sequencer/Sequencer.cpp \
    -o "$OUT"
"$OUT"
