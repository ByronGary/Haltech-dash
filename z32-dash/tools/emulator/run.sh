#!/bin/sh
# Boots a headless Android 10 emulator at 1024x600 inside Docker (reaches /dev/kvm without
# sudo). Needs the AVD "atoto" (see CLAUDE.md). Drive it with:
#   docker exec z32emu ~/Android/Sdk/platform-tools/adb <command>
# The repo's parent folder is mounted read-only at /work. Stop with: docker rm -f z32emu
set -e
cd "$(dirname "$0")"
docker build -q -t z32-emu .
docker rm -f z32emu >/dev/null 2>&1 || true
# A forced stop leaves lock files that make the emulator refuse to start.
rm -rf "$HOME"/.android/avd/atoto.avd/*.lock
docker run -d --name z32emu --device /dev/kvm \
  --user "$(id -u):$(id -g)" --group-add "$(stat -c %g /dev/kvm)" \
  -e HOME="$HOME" -e ANDROID_HOME="$HOME/Android/Sdk" -e ANDROID_AVD_HOME="$HOME/.android/avd" \
  -v "$HOME/Android/Sdk:$HOME/Android/Sdk" -v "$HOME/.android:$HOME/.android" \
  -v "$(cd ../../.. && pwd):/work:ro" \
  z32-emu "$HOME/Android/Sdk/emulator/emulator" -avd atoto -no-window -no-audio \
  -no-boot-anim -no-snapshot -gpu swiftshader_indirect -no-metrics
