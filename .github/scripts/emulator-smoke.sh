#!/usr/bin/env bash
# Teste automático no emulador (roda no GitHub Actions, emulador em inglês).
# 1) instala e abre; 2) pula o assistente; 3) Simulação + Teste local: confere pacotes OSC e a frequência;
# 4) Câmera (virtual do emulador): confere câmera e MediaPipe; 5) gira a tela e vai para segundo plano;
# 6) nega a permissão da câmera e confere que o app NÃO fecha. Salva prints, logs e um relatório.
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

dump_ui() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1
}

# Toca no elemento cujo texto casa com a expressão regular $1 (texto inteiro).
# Se não achar, rola a tela para baixo e depois para cima procurando.
tap_text() {
  local xy=""
  for attempt in 1 2 3 4 5 6 7 8 9 10; do
    if [ "$attempt" -ge 2 ] && [ "$attempt" -le 5 ]; then adb shell input swipe 540 1500 540 700 300; sleep 1; fi
    if [ "$attempt" -ge 6 ]; then adb shell input swipe 540 700 540 1500 300; sleep 1; fi
    dump_ui
    xy=$(python3 - "$1" "$OUT/ui.xml" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
pat, path = sys.argv[1], sys.argv[2]
try:
    root = ET.parse(path)
except Exception:
    sys.exit(0)
for n in root.iter("node"):
    t = n.get("text") or ""
    if re.fullmatch(pat, t, re.I):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        if x2 > x1 and y2 > y1:
            print((x1 + x2) // 2, (y1 + y2) // 2)
            break
PY
)
    [ -n "$xy" ] && break
  done
  if [ -z "$xy" ]; then say "  (não achei na tela: '$1')"; return 1; fi
  adb shell input tap $xy
  sleep 1
}

screen_has() {
  dump_ui
  python3 - "$1" "$OUT/ui.xml" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
pat, path = sys.argv[1], sys.argv[2]
texts = [n.get("text") or "" for n in ET.parse(path).iter("node")]
sys.exit(0 if any(re.search(pat, t, re.I) for t in texts) else 1)
PY
}

# Rola a barra de abas (as abas da ponta ficam fora da tela). $1 = left ou right.
scroll_tabs() {
  dump_ui
  local y
  y=$(python3 - "$OUT/ui.xml" <<'PY'
import re, sys
import xml.etree.ElementTree as ET
tabs = {"Home", "Calibration", "Trackers", "Smoothing", "Advanced", "Diagnostics"}
for n in ET.parse(sys.argv[1]).iter("node"):
    if (n.get("text") or "") in tabs:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        if y2 > y1:
            print((y1 + y2) // 2)
            break
PY
)
  [ -z "$y" ] && return 1
  if [ "$1" = "left" ]; then adb shell input swipe 1000 "$y" 80 "$y" 300; else adb shell input swipe 80 "$y" 1000 "$y" 300; fi
  sleep 1
}

alive() { [ -n "$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r')" ]; }
# Só a etiqueta CamFBT, nível info para cima (I inclui avisos e erros).
applog() { adb logcat -d -s CamFBT:I > "$OUT/logcat-camfbt.txt"; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }

say "== Teste no emulador ($APK): Android $(adb shell getprop ro.build.version.release | tr -d '\r') (API $(adb shell getprop ro.build.version.sdk | tr -d '\r')) =="

adb uninstall "$PKG" >/dev/null 2>&1 || true
if adb install "$APK" > "$OUT/install.txt" 2>&1; then ok "instalação (adb install)"; else bad "instalação: $(cat "$OUT/install.txt")"; exit 1; fi
adb shell pm grant "$PKG" android.permission.CAMERA
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
adb logcat -c

adb shell am start -W -n "$PKG/.MainActivity" > "$OUT/start.txt" 2>&1
sleep 6
if alive; then ok "app abriu sem travar"; else bad "app não está rodando depois de abrir"; fi
shot 01-assistente
if tap_text "Skip"; then ok "assistente de primeira execução apareceu e foi pulado"; else bad "assistente não apareceu"; fi
shot 02-inicio

# ---------- Simulação + Teste local (loopback) ----------
tap_text "Simulation" || bad "opção Simulation não encontrada"
tap_text "Local test" || bad "opção Local test não encontrada"
if tap_text "Connect"; then
  sleep 12
  shot 03-simulacao
  applog
  if grep -qE "Loopback: recebido /tracking/trackers/1/position ,fff \[" "$OUT/logcat-camfbt.txt"; then
    ok "pacote OSC do tracker 1 chegou no receptor interno: $(grep -oE 'Loopback: recebido /tracking/trackers/1/position ,fff \[[^]]*\]' "$OUT/logcat-camfbt.txt" | head -1)"
  else
    bad "nenhum pacote do tracker 1 no receptor interno"
  fi
  HZ=$(grep -oE "Loopback: [0-9]+[.,][0-9] Hz em /tracking/trackers/1/position" "$OUT/logcat-camfbt.txt" | tail -1 | grep -oE "[0-9]+[.,][0-9]" | tr ',' '.')
  say "Frequência medida no receptor (tracker 1, posição): ${HZ:-nenhuma} Hz (configurado: 45 Hz)"
  HZI=${HZ%.*}
  if [ -n "$HZI" ] && [ "$HZI" -ge 30 ] && [ "$HZI" -le 60 ]; then ok "frequência entre 30 e 60 Hz"; else bad "frequência fora de 30–60 Hz"; fi
  for a in 3/position 4/position 1/rotation head/position; do
    if grep -q "/tracking/trackers/$a" "$OUT/logcat-camfbt.txt"; then ok "endereço /tracking/trackers/$a recebido"; else bad "endereço /tracking/trackers/$a não recebido"; fi
  done
  # Volta ao topo da tela e rola as abas para achar "Diagnostics".
  for _ in 1 2 3; do adb shell input swipe 540 700 540 1800 200; done
  scroll_tabs left; scroll_tabs left
  # Fotos de cada aba (para conferir o visual), com a simulação rodando.
  for TAB in Calibration Trackers Smoothing Advanced; do
    if tap_text "$TAB"; then sleep 2; shot "04-aba-$(echo $TAB | tr 'A-Z' 'a-z')"; else scroll_tabs left; tap_text "$TAB" && { sleep 2; shot "04-aba-$(echo $TAB | tr 'A-Z' 'a-z')"; }; fi
  done
  if tap_text "Diagnostics"; then
    sleep 2; shot 04-diagnostico; ok "aba Diagnostics abriu"
    scroll_tabs right; scroll_tabs right
    tap_text "Home" || bad "aba Home não encontrada"
  else
    bad "aba Diagnostics não encontrada"
  fi
  tap_text "Disconnect" || bad "botão Disconnect não encontrado"
  sleep 2
else
  bad "botão Connect não encontrado"
fi

# ---------- Câmera (virtual do emulador) + MediaPipe ----------
tap_text "Camera" || bad "opção Camera não encontrada"
if tap_text "Connect"; then
  sleep 20
  shot 05-camera
  applog
  if grep -q "Câmera FRONT ligada" "$OUT/logcat-camfbt.txt"; then ok "câmera frontal ligada"; else bad "câmera não ligou"; fi
  MODEL=$(grep -oE "Modelo [A-Z]+ carregado \((GPU|CPU)\)" "$OUT/logcat-camfbt.txt" | head -1)
  if [ -n "$MODEL" ]; then ok "MediaPipe: $MODEL"; else bad "MediaPipe não carregou o modelo"; fi
  CAMFPS=$(grep -oE "Desempenho: câmera [0-9]+[.,][0-9] fps" "$OUT/logcat-camfbt.txt" | tail -1 | grep -oE "[0-9]+[.,][0-9]" | tr ',' '.')
  say "FPS da câmera no emulador: ${CAMFPS:-nenhum} (o emulador é lento; no celular a meta é 30)"
  if [ -n "$CAMFPS" ] && [ "${CAMFPS%.*}" -ge 1 ]; then ok "câmera entregando frames ao MediaPipe"; else bad "câmera sem frames"; fi

  adb shell settings put system user_rotation 1
  sleep 4
  shot 06-deitado
  adb shell settings put system user_rotation 0
  sleep 3
  if alive; then ok "app sobreviveu à rotação da tela"; else bad "app fechou ao girar a tela"; fi
  adb shell input keyevent KEYCODE_HOME
  sleep 4
  if alive; then ok "rastreamento continua com o app em segundo plano (serviço)"; else bad "app morreu em segundo plano"; fi
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
  sleep 4
  tap_text "Disconnect" || bad "botão Disconnect não encontrado (depois de voltar)"
  sleep 2
else
  bad "botão Connect não encontrado (câmera)"
fi

# ---------- Rede local (Android 17+): enviar a um IP da rede de casa ----------
# 10.0.2.2 é o computador que roda o emulador (endereço privado = "rede local" para o Android).
API_LEVEL=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
if [ "${API_LEVEL:-0}" -ge 37 ]; then
  tap_text "Simulation" || bad "opção Simulation não encontrada (rede local)"
  tap_text "VRChat \(IP\)" || bad "opção VRChat (IP) não encontrada"
  if tap_text "Quest/PC IP"; then
    adb shell input text "10.0.2.2"
    # Enter no IP passa para a porta; Enter na porta ("Concluir") fecha o teclado.
    adb shell input keyevent 66
    sleep 1
    adb shell input keyevent 66
    sleep 2
    if screen_has "^10\.0\.2\.2$"; then ok "IP 10.0.2.2 digitado"; else bad "IP não foi digitado"; fi
  else
    bad "campo de IP não encontrado"
  fi
  adb logcat -c
  if tap_text "Connect"; then
    sleep 3
    shot 07a-pedido-rede-local
    if tap_text "Don.t allow"; then
      sleep 3
      shot 07b-rede-local-negada
      if alive; then ok "app não fechou ao negar a rede local"; else bad "app fechou ao negar a rede local"; fi
      if screen_has "local network permission"; then ok "aviso de rede local negada aparece na tela"; else bad "aviso de rede local não apareceu"; fi
      if tap_text "Allow local network"; then
        sleep 3
        if tap_text "Allow"; then
          sleep 2
          ok "permissão de rede local concedida pelo diálogo"
        else
          bad "diálogo de rede local não apareceu na segunda vez"
        fi
      else
        bad "botão Allow local network não encontrado"
      fi
      tap_text "Connect" || bad "botão Connect não encontrado (depois de permitir)"
      sleep 12
      shot 07c-enviando-rede-local
      applog
      if grep -q "Iniciando: fonte=SIMULATION, destino=VRCHAT 10.0.2.2:9000" "$OUT/logcat-camfbt.txt"; then ok "sessão iniciada para 10.0.2.2:9000"; else bad "sessão para 10.0.2.2 não iniciou"; fi
      if grep -q "EPERM" "$OUT/logcat-camfbt.txt"; then bad "envio bloqueado (EPERM) mesmo com a permissão"; else ok "nenhum EPERM com a permissão de rede local"; fi
      PPS=$(grep -oE "OSC [0-9]+ pacotes/s" "$OUT/logcat-camfbt.txt" | tail -1 | grep -oE "[0-9]+")
      say "Pacotes OSC por segundo enviados a 10.0.2.2: ${PPS:-0}"
      if [ "${PPS:-0}" -gt 50 ]; then ok "pacotes saindo para a rede local"; else bad "nenhum pacote saindo para a rede local"; fi
      tap_text "Disconnect" || bad "botão Disconnect não encontrado (rede local)"
      sleep 2
    else
      bad "o pedido de permissão de rede local não apareceu"
    fi
  else
    bad "botão Connect não encontrado (rede local)"
  fi
else
  say "Rede local: teste pulado (emulador com API $API_LEVEL; a regra vale a partir da API 37)"
fi

# ---------- Permissão da câmera negada ----------
adb shell pm revoke "$PKG" android.permission.CAMERA   # o Android fecha o app ao revogar
sleep 2
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1
sleep 5
# Isola o teste: só a câmera pede permissão (teste local não precisa de rede local).
tap_text "Camera" || bad "opção Camera não encontrada (teste de permissão)"
tap_text "Local test" || bad "opção Local test não encontrada (teste de permissão)"
if tap_text "Connect"; then
  sleep 3
  shot 07-pedido-permissao
  if tap_text "Don.t allow"; then
    sleep 3
    shot 08-permissao-negada
    if alive; then ok "app não fechou ao negar a câmera"; else bad "app fechou ao negar a câmera"; fi
    if screen_has "Camera permission denied"; then ok "aviso de permissão negada aparece na tela"; else bad "aviso de permissão negada não apareceu"; fi
  else
    bad "diálogo de permissão não apareceu"
  fi
else
  bad "botão Connect não encontrado (teste de permissão)"
fi

adb logcat -d > "$OUT/logcat-completo.txt"
applog
if grep -A3 "FATAL EXCEPTION" "$OUT/logcat-completo.txt" | grep -q "$PKG"; then
  bad "travamento (FATAL EXCEPTION) no log"
  grep -A25 "FATAL EXCEPTION" "$OUT/logcat-completo.txt" | tee -a "$REPORT"
else
  ok "nenhum travamento no log"
fi

say "--- Últimas linhas do log do app (CamFBT):"
tail -n 45 "$OUT/logcat-camfbt.txt" | sed 's/^/  /' | tee -a "$REPORT" >/dev/null

say "== Fim ($APK): $([ $FAIL -eq 0 ] && echo 'TUDO PASSOU' || echo 'HOUVE FALHAS') =="
exit $FAIL
