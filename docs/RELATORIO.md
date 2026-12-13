# CamFBT — Relatório final (Fase 9: validação)

Versão validada: **1.0.9** (versionCode 9), commit `d6941b3`, branch `claude/intelligent-feynman-3nz3bs`.

## 1. Verificações automáticas (feitas de verdade)

Feitas em dois lugares: no ambiente do Claude (Linux com Android SDK) e no GitHub Actions (com um emulador Android 15 x86_64).

| # | Item | Resultado | Evidência |
|---|---|---|---|
| 1 | Build limpo | **Passou** | `./gradlew testDebugUnitTest lintDebug assembleDebug` → `BUILD SUCCESSFUL` (local e no GitHub) |
| 1 | Testes unitários | **Passou** | 66 executados, 0 falhas (matemática 3D, Euler ZXY, conversão de coordenadas, filtros, trackers, anti-afundar, calibração, pacotes OSC, UDP em 127.0.0.1) |
| 2 | Lint | **Passou** | 0 avisos e 0 erros (13 avisos corrigidos ao longo das fases) |
| 3 | Assinatura (`apksigner verify --verbose`) | **Passou** | debug: "Verifies", esquema v2, CN=Android Debug; release: "Verifies", esquema v2, CN=CamFBT, SHA-256 `3591b2ef…a507` |
| 4 | Inspeção (`aapt2 dump badging`) | **Passou** | `com.camfbt.app`, minSdk 28, targetSdk 37, ABIs arm64-v8a e armeabi-v7a, permissões listadas na seção 3 |
| 4 | Alinhamento 16 KB (Android 15+) | **Passou** | `zipalign -c -P 16` OK; todas as bibliotecas nativas com segmentos alinhados em 0x4000 |
| 4 | Telemetria do MediaPipe removida | **Passou** | o APK de release só contém o substituto vazio (8 classes); nenhum serviço de envio no manifesto; nenhum endereço de servidor do Google no código |
| 5 | Emulador: ver seção 2 | ver abaixo | relatório do GitHub Actions |

## 2. Teste automático no emulador (GitHub Actions, Android 15)

Executado no GitHub Actions (build `build-5`, conclusão **success**) em um emulador Android 15 (API 35, x86_64),
duas vezes: com o APK de **debug** e com o APK de **release encolhido pelo R8** (o que testa as regras do MediaPipe).
Relatório completo na página da versão: https://github.com/umapersonnormal/Fbtnagi/releases/tag/build-5

| Verificação | Debug | Release (R8) |
|---|---|---|
| Instalação (`adb install`) | Passou | Passou |
| Abre sem travar | Passou | Passou |
| Assistente de primeira execução aparece | Passou | Passou |
| Simulação + Teste local: pacote `/tracking/trackers/1/position ,fff [-0.000, 0.920, 0.000]` recebido | Passou | Passou |
| Frequência medida no receptor (configurado 45 Hz) | 42,4 Hz | **45,1 Hz** |
| Endereços `/1/rotation`, `/3/position`, `/4/position`, `/head/position` recebidos | Passou | Passou |
| Aba Diagnóstico abre | Passou | Passou |
| Câmera frontal liga (câmera virtual do emulador) | Passou | Passou |
| MediaPipe carrega o modelo Full (a GPU do emulador falhou e o app passou sozinho para a CPU) | Passou | Passou |
| Câmera entrega frames ao MediaPipe (~16 fps no emulador) | Passou | Passou |
| Gira a tela sem fechar | Passou | Passou |
| Continua rastreando com o app em segundo plano (serviço) | Passou | Passou |
| Nega a permissão da câmera: app não fecha e mostra o aviso | Passou | Passou |
| Nenhum travamento (FATAL EXCEPTION) no log | Passou | Passou |

O APK publicado foi baixado de novo pelo link público (`releases/latest/download/CamFBT-debug.apk`) e conferido:
SHA-256 `991e6c03…5072`, assinatura válida.

## 3. Permissões do APK (e por quê)

| Permissão | Por quê |
|---|---|
| `ACCESS_LOCAL_NETWORK` | **Android 17:** sem ela, o Android bloqueia o envio ao Quest/PC na rede de casa (erro EPERM). Pedida ao conectar. |
| `CAMERA` | Ver o seu corpo (pedida na hora; se negar, o app não fecha e o modo Simulação funciona). |
| `INTERNET` | Enviar os pacotes OSC (UDP) para o Quest/PC. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CAMERA`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Serviço com notificação para o rastreamento não morrer com a tela apagada. O Android 14+ exige declarar o tipo. |
| `CHANGE_NETWORK_STATE` | Exigida pelo Android para o tipo de serviço "connectedDevice" (usado no modo Simulação). Permissão comum, sem pergunta. |
| `POST_NOTIFICATIONS` | Mostrar a notificação do serviço (Android 13+ pergunta; se negar, funciona do mesmo jeito). |
| `WAKE_LOCK` | Manter processador e Wi-Fi acordados durante o rastreamento. |
| `VIBRATE` | Vibrar na contagem da calibração. |
| `com.camfbt.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Adicionada sozinha pela biblioteca AndroidX; interna do app, não dá acesso a nada. |

**Não** usa localização, `ACCESS_WIFI_STATE`, contatos, armazenamento nem microfone.

## 4. Desvios da especificação (com motivo)

- **minSdk 28 (Android 9) em vez de 26**: o MediaPipe 1.3.0 exige Android 9+. Forçar o 26 poderia travar em aparelhos antigos. Não afeta o seu Android 17.
- **Permissões além de CAMERA e INTERNET**: as da tabela acima; todas vêm de pedidos da especificação (serviço em segundo plano, vibração, notificação).
- **Prévia da câmera**: em vez do PreviewView, a tela mostra a mesma imagem que a IA analisou. Assim o esqueleto bate exatamente com a foto.
- **Telemetria do MediaPipe**: a biblioteca de estatísticas do Google que vem com o MediaPipe foi removida e trocada por uma versão vazia, para cumprir "sem telemetria".

## 5. Checklist no SEU celular (não testado: só você pode fazer)

Marque cada item como **passou** ou **falhou**. Se falhar: **Diagnóstico > Copiar logs** e cole na conversa.

| # | Teste | Como fazer | O que deve acontecer |
|---|---|---|---|
| 6 | Instalar e abrir | Baixe em https://github.com/umapersonnormal/Fbtnagi/releases/latest > Assets > **CamFBT-debug.apk** e instale (passo a passo em docs/FASE8.md). Abra o app. | Abre o assistente "Bem-vindo ao CamFBT" (passo 1 de 4), sem travar. |
| 7 | Negar e conceder a câmera | No assistente (passo 4), toque em **Permitir câmera** e escolha **Não permitir**. Conclua o assistente. No Início, deixe **Câmera** e toque em **Conectar** → negue de novo. Depois toque em **Abrir configurações do app** > Permissões > Câmera > Permitir. Volte e toque em **Conectar**. | Ao negar, o app **não fecha** e mostra "Permissão da câmera negada…". Depois de permitir, a câmera aparece. |
| 8 | Teste local (loopback) | Início: **Simulação** + **Teste local** > **Conectar**. Vá em **Diagnóstico** e desça até "Teste local (loopback)". | Aparecem `/tracking/trackers/1/position`, `/1/rotation`, `/3/…`, `/4/…` e `/head/position`, cada um com **cerca de 45 Hz** (o padrão), tipo `,fff`, valores mudando. "Pacotes recebidos" só aumenta. |
| 9 | Simulação + eixos | Ainda conectado, em **Diagnóstico**, veja o esqueleto 3D (visão Espelho). | O boneco agacha e marcha. Quando a perna **laranja** (direita) sobe, o pé laranja sobe. Os eixos coloridos giram junto. O pé apoiado ganha um anel verde. Nenhum ponto fica abaixo da grade (chão). |
| 9b | Câmera de verdade | Desconecte; escolha **Câmera** + **Teste local**; conecte; fique a 2–3 m, corpo inteiro visível. Levante a perna direita. | O esqueleto aparece sobre a imagem. No Diagnóstico, a perna **laranja** sobe. Se subir a azul, ligue "Inverter esquerda/direita" (Avançado). |
| 10 | Robustez | (a) Digite `192.168.0.300` no IP. (b) Conectado ao VRChat, desligue o Wi-Fi por 10 s e religue. (c) Aperte o botão Início do celular e volte ao app. (d) Gire o celular. | (a) Campo vermelho e botão Conectar desligado. (b) Aparece "Erro de rede…" e depois volta a enviar sozinho. (c) A notificação "CamFBT está rastreando" continua e, ao voltar, tudo segue. (d) Nada fecha nem se perde. |
| 11 | Desempenho por 10 min | Conecte com a câmera e deixe rastreando 10 minutos. Olhe os números no Início e o gráfico no Diagnóstico. | Meta: **fps pose ≥ 30** e **latência < 100 ms** (não garantido; depende do celular). Anote a temperatura e a bateria no início e no fim. Se passar de ~43 °C, use o Modo econômico. |
| 12 | VRChat real | No Quest: Menu Radial > Options > OSC > Enabled. No app: IP do Quest, porta 9000, **Câmera**, **VRChat (IP)**, **Conectar**. Toque em **CALIBRAR**, fique em T-pose de frente para a câmera até ouvir "Calibrado". No VRChat, calibre o corpo inteiro em T-pose. | O avatar acompanha quadril e pés. Agachar faz o avatar agachar (não afundar). Se nada aparecer, desconecte e use **Trackers > Enviar tracker de teste** com o modelo "System" no VRChat. |

## 6. O que ficou sem testar e por quê

- **Câmera real com uma pessoa**: o emulador só tem uma câmera virtual (sala 3D, sem pessoa). O MediaPipe carregou e processou os frames, mas a precisão do esqueleto só aparece com você na frente do S24 FE.
- **Desempenho no S24 FE** (FPS, latência abaixo de 100 ms, temperatura em 10 minutos): o emulador não representa o celular.
- **VRChat no Quest**: não tenho Quest nem VRChat. A documentação não confirma o OSC Trackers no Quest sem cabo (apps da comunidade dizem que funciona).
- **Wi-Fi real e tela apagada no Samsung**: o serviço foi testado no emulador indo para o segundo plano, mas a economia de bateria da Samsung pode se comportar diferente.
- **Voz da calibração**: depende do motor de voz instalado no celular.
- **Instalação com a "verificação de desenvolvedor" do Android 17**: não tenho certeza de como aparece no Brasil.

## 7. O APK está pronto?

**Sim, os itens críticos passaram**: build, testes, assinatura, instalação (no emulador) e OSC correto no loopback
(endereços, tipo `,fff`, valores e frequência de 30 a 60 Hz), no APK de debug e no de release.

Isso **não** quer dizer que o rastreamento já está bom no seu corpo e no seu VRChat: os itens 6 a 12 da seção 5
dependem do celular real, da câmera com você na frente e do Quest, e ainda não foram testados.

Arquivos:
- **CamFBT-debug.apk 1.0.9**: https://github.com/umapersonnormal/Fbtnagi/releases/latest (recomendado para testar).
- **CamFBT-release-1.0.9.apk**: assinado com a sua chave secreta (CN=CamFBT, SHA-256 do certificado `3591b2ef…a507`),
  enviado na conversa. Não instala por cima do debug (assinaturas diferentes): desinstale antes de trocar.

## 8. Limitações honestas (uma câmera só)

- **Profundidade (frente/trás)** é estimada: chutes para frente aparecem menores. Mitigação: escala pela altura, filtros, enviar poucos trackers (o IK do VRChat completa).
- **Pés escondidos** (perna na frente da outra): o app segura a última posição boa e baixa a confiança.
- **Esquerda/direita** pode trocar de costas ou de lado: fique de frente; existe "Inverter esquerda/direita".
- **Tremedeira**: One Euro + zona morta + rejeição de saltos. Ainda pode tremer um pouco com pouca luz.
- **Atraso**: câmera + IA + filtro + Wi-Fi. Previsão leve ajuda, mas não zera.
- **Pulos** não aparecem (o pé mais baixo é sempre colocado no chão).
- **Girar o pé/quadril** finamente é difícil de ver numa foto.

## 9. Se der errado: os 5 problemas mais comuns

1. **Não instala**: desinstale versões com outra assinatura (debug × release); permita "fontes desconhecidas"; me mande a mensagem exata se aparecer algo sobre "desenvolvedor".
2. **Esqueleto não aparece / "nenhum corpo detectado"**: afaste-se até aparecer da cabeça aos pés, melhore a luz, use o modelo Full; veja se a IA está na GPU (Início).
3. **Nada no VRChat**: OSC ligado no VRChat? IP certo (o do Quest muda após reiniciar)? Mesma rede Wi-Fi (não a de convidados)? Use "Enviar tracker de teste" com o modelo "System".
4. **Perna trocada ou avatar virado**: confira no Diagnóstico (perna laranja = direita); ligue "Inverter esquerda/direita"; recalibre de frente para a câmera e depois no VRChat.
5. **Tremendo ou atrasado**: predefinição "Suave" (menos tremor) ou "Rápido" (menos atraso); celular quente → Modo econômico.

Em qualquer erro: **Diagnóstico > Copiar logs** e cole na conversa.

## 10. Próximos passos sugeridos

- **Duas câmeras** (dois celulares, um de frente e um de lado) para resolver a profundidade e as oclusões.
- **Mãos e rosto** com o MediaPipe Hands/Face (dedos por OSC de parâmetros de avatar, expressões).
- **Outras formas de enviar ao VRChat**: driver SteamVR (como o Driver4VR) para PCVR, ou o protocolo do SlimeVR Server.
- **Sensores do celular** (acelerômetro) para corrigir automaticamente a inclinação da câmera.
- **Calibração contínua** do chão e da escala enquanto você se mexe.

## 11. Correção depois do primeiro teste no celular: erro EPERM (Android 17)

**Problema relatado:** ao conectar ao VRChat, aparecia "Erro de rede: sendto failed: EPERM (Operation not permitted)".

**Causa (confirmada na documentação oficial):** no Android 17, apps feitos para o Android 17 ficam bloqueados de falar
com aparelhos da rede local (Quest/PC) sem a permissão `ACCESS_LOCAL_NETWORK` (grupo "Dispositivos próximos").
No UDP, o bloqueio aparece como EPERM. Fonte: https://developer.android.com/privacy-and-security/local-network-permission

**Correção (versão 1.0.14):** o app declara a permissão, pede ao tocar em Conectar (e no tracker de teste), mostra um
aviso claro com os botões "Permitir rede local" e "Abrir configurações do app", e reconhece o EPERM para explicar a causa.

**Validação automática (GitHub Actions, build `build-9`, emulador Android 17 / API 37, debug e release):**

| Verificação | Debug | Release (R8) |
|---|---|---|
| Negar a rede local: app não fecha e mostra o aviso | Passou | Passou |
| Permitir pelo botão "Allow local network" | Passou | Passou |
| Sessão para 10.0.2.2:9000 (IP privado = rede local) sem EPERM | Passou | Passou |
| Pacotes OSC por segundo saindo para a rede local | 286 | 294 |
| Todos os outros testes do emulador (loopback 44–45 Hz, câmera, MediaPipe, rotação, segundo plano, câmera negada) | Passou | Passou |

O teste no emulador passou a usar o **Android 17** (antes era o 15), igual ao celular.

## 12. Teste real do usuário (Galaxy S24 FE, Android 17, VRChat no Quest sem cabo)

| Item | Resultado | Evidência |
|---|---|---|
| 12. Teste real no VRChat (versão 1.0.14) | **Passou** | Relato do usuário: "deu tudo certo" no VRChat. Com a suavização no máximo, o movimento ficou um pouco atrasado (esperado: mais suavização = mais atraso). |

Os demais itens da seção 5 (6 a 11) não foram relatados um por um.
