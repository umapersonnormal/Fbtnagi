#!/usr/bin/env bash
# Liga um emulador Android (de preferência Android 17 / API 37, igual ao celular do usuário)
# e roda o teste automático com os APKs de debug e de release.
# Tudo o que acontece na preparação vai para reports/emulator-setup.txt (aparece na página Releases).
set -uo pipefail

SDK="${ANDROID_HOME:?ANDROID_HOME não definido}"
SM="$SDK/cmdline-tools/latest/bin/sdkmanager"
AM="$SDK/cmdline-tools/latest/bin/avdmanager"
mkdir -p reports
LOG=reports/emulator-setup.txt
: > "$LOG"
note() { echo "$*" | tee -a "$LOG"; }

yes | "$SM" --licenses > /dev/null 2>&1 || true
note "Instalando emulador e platform-tools..."
"$SM" "emulator" "platform-tools" > /dev/null 2>&1 || note "aviso: falha ao atualizar emulator/platform-tools"
export PATH="$SDK/emulator:$SDK/platform-tools:$PATH"
# A mesma pasta de AVDs para o avdmanager (que cria) e para o emulator (que procura).
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
note "Versão do emulador: $(emulator -version 2>/dev/null | head -1)"

booted=""
for IMG in "system-images;android-37.0;google_apis;x86_64" "system-images;android-36.1;google_apis;x86_64" "system-images;android-36;google_apis;x86_64"; do
  note "== Tentando $IMG"
  if ! "$SM" "$IMG" > /tmp/sdk-img.log 2>&1; then
    note "falha ao baixar a imagem:"; tail -5 /tmp/sdk-img.log | tee -a "$LOG"; continue
  fi
  if ! echo no | "$AM" create avd -n camfbt -k "$IMG" -d pixel_6 -p "$ANDROID_AVD_HOME/camfbt.avd" --force > /tmp/avd.log 2>&1; then
    note "falha ao criar o AVD:"; tail -5 /tmp/avd.log | tee -a "$LOG"; continue
  fi
  emulator -avd camfbt -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -no-snapshot \
    -camera-back emulated -camera-front emulated -memory 4096 > /tmp/emulator.log 2>&1 &
  EMU_PID=$!
  adb wait-for-device > /dev/null 2>&1 &
  for i in $(seq 1 120); do
    if ! kill -0 "$EMU_PID" 2>/dev/null; then note "o emulador fechou sozinho"; break; fi
    if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then booted="$IMG"; break; fi
    sleep 5
  done
  if [ -n "$booted" ]; then
    note "Ligado: $IMG em ~$((i * 5)) s (Android $(adb shell getprop ro.build.version.release | tr -d '\r'), API $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
    break
  fi
  note "não ligou; AVDs: $(emulator -list-avds 2>/dev/null | tr '\n' ' '); últimas linhas do emulador:"; tail -8 /tmp/emulator.log | tee -a "$LOG"
  kill "$EMU_PID" 2>/dev/null; sleep 3; adb kill-server > /dev/null 2>&1
done

if [ -z "$booted" ]; then
  note "FALHOU: nenhum emulador ligou."
  exit 1
fi

adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell input keyevent 82 > /dev/null 2>&1 || true
sleep 10

bash .github/scripts/emulator-smoke.sh app-emulator-debug.apk emulator-debug; A=$?
bash .github/scripts/emulator-smoke.sh app-emulator-release.apk emulator-release; B=$?
adb emu kill > /dev/null 2>&1 || true
exit $((A | B))
