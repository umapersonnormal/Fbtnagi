#!/usr/bin/env bash
# Teste automático no emulador (roda no GitHub Actions):
# instala o APK, abre o app, toca em "Send 1 test packet", confere no log que o pacote
# voltou pelo loopback, liga o envio contínuo de 30 Hz, mede a frequência na tela,
# gira a tela e confere que o app não fechou. Salva prints e um relatório.
set -uo pipefail

APK="$1"
OUT="${2:-emulator-report}"
PKG="com.camfbt.app"
mkdir -p "$OUT"
REPORT="$OUT/report.txt"
: > "$REPORT"
FAIL=0

say() { echo "$*" | tee -a "$REPORT"; }
ok() { say "PASSOU: $*"; }
bad() { say "FALHOU: $*"; FAIL=1; }

# Toca no centro do elemento da tela cujo texto é exatamente $1.
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1
  local xy
  xy=$(python3 - "$1" "$OUT/ui.xml" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
text, path = sys.argv[1], sys.argv[2]
for n in ET.parse(path).iter("node"):
    if n.get("text") == text:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
  if [ -z "$xy" ]; then return 1; fi
  adb shell input tap $xy
}

# Todo o texto visível na tela, um por linha.
screen_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1
  python3 - "$OUT/ui.xml" <<'PY'
import sys
import xml.etree.ElementTree as ET
for n in ET.parse(sys.argv[1]).iter("node"):
    t = n.get("text")
    if t:
        print(t)
PY
}

alive() { [ -n "$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" ]; }

say "== Teste no emulador: $(adb shell getprop ro.build.version.release | tr -d '\r') (API $(adb shell getprop ro.build.version.sdk | tr -d '\r')) =="

if adb install -r "$APK" >"$OUT/install.txt" 2>&1; then ok "adb install -r"; else bad "adb install: $(cat "$OUT/install.txt")"; exit 1; fi

adb logcat -c
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
adb shell am start -W -n "$PKG/.MainActivity" >"$OUT/start.txt" 2>&1
sleep 8
if alive; then ok "app abriu e continua rodando"; else bad "app não está rodando depois de abrir"; fi
adb exec-out screencap -p >"$OUT/01-aberto.png"

# 1 pacote pelo loopback
if tap_text "Send 1 test packet"; then
  sleep 3
  adb logcat -d -s CamFBT:I >"$OUT/logcat-camfbt.txt"
  if grep -q "Loopback: recebido /tracking/trackers/1/position ,fff \[0.100, 1.000, -0.250\] (52 bytes)" "$OUT/logcat-camfbt.txt"; then
    ok "loopback recebeu /tracking/trackers/1/position ,fff [0.100, 1.000, -0.250] (52 bytes)"
  else
    bad "loopback não registrou o pacote esperado"
  fi
else
  bad "botão 'Send 1 test packet' não encontrado"
fi
adb exec-out screencap -p >"$OUT/02-um-pacote.png"

# Envio contínuo a 30 Hz
if tap_text "Continuous send (30 Hz)"; then
  sleep 5
  screen_text >"$OUT/tela-continuo.txt"
  adb exec-out screencap -p >"$OUT/03-continuo-30hz.png"
  HZ=$(grep -oE '[0-9]+[.,][0-9] Hz' "$OUT/tela-continuo.txt" | head -1)
  say "Frequência mostrada na tela: ${HZ:-nenhuma}"
  HZNUM=$(echo "${HZ:-0}" | tr ',' '.' | grep -oE '^[0-9]+')
  if [ -n "$HZNUM" ] && [ "$HZNUM" -ge 25 ] && [ "$HZNUM" -le 35 ]; then ok "envio contínuo perto de 30 Hz"; else bad "frequência fora de 25-35 Hz"; fi
  tap_text "Stop continuous send" || bad "botão de parar não encontrado"
else
  bad "botão 'Continuous send (30 Hz)' não encontrado"
fi

# Girar a tela e voltar
adb shell settings put system user_rotation 1
sleep 3
adb exec-out screencap -p >"$OUT/04-deitado.png"
adb shell settings put system user_rotation 0
sleep 2
if alive; then ok "app sobreviveu à rotação da tela"; else bad "app fechou ao girar a tela"; fi

# Segundo plano e volta
adb shell input keyevent KEYCODE_HOME
sleep 2
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
sleep 3
if alive; then ok "app voltou do segundo plano"; else bad "app fechou ao ir para o segundo plano"; fi

adb logcat -d >"$OUT/logcat-completo.txt"
if grep -q "FATAL EXCEPTION" "$OUT/logcat-completo.txt" && grep -A3 "FATAL EXCEPTION" "$OUT/logcat-completo.txt" | grep -q "$PKG"; then
  bad "travamento (FATAL EXCEPTION) no log"
  grep -A20 "FATAL EXCEPTION" "$OUT/logcat-completo.txt" | tee -a "$REPORT"
else
  ok "nenhum travamento no log"
fi

say "== Fim: $([ $FAIL -eq 0 ] && echo 'TUDO PASSOU' || echo 'HOUVE FALHAS') =="
exit $FAIL
