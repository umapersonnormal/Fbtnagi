# CamFBT

App Android de **Full Body Tracking por câmera** para o VRChat: usa a câmera do celular e o MediaPipe para
estimar a pose do corpo e envia trackers (quadril, pés, joelhos, peito, cotovelos) por **OSC via Wi-Fi**.
Funciona com o VRChat no Quest (sem cabo) ou no PC. Sem hardware de rastreamento.

> Seja realista: uma câmera só não tem a precisão de trackers físicos (profundidade estimada, pés escondidos,
> um pouco de tremedeira e atraso). O app reduz isso com filtros, trava no chão e calibração.

## Baixar o APK no celular

Abra no navegador do celular **https://github.com/umapersonnormal/Fbtnagi/releases/latest** e toque em
**CamFBT-debug.apk** (em "Assets"). Passo a passo completo em [docs/FASE8.md](docs/FASE8.md).

## Como usar (resumo)

1. VRChat: **Menu Radial > Options > OSC > Enabled**.
2. CamFBT: digite o **IP do Quest/PC** e a porta **9000** (mesma rede Wi-Fi).
3. Toque em **Conectar**: a câmera aparece com o esqueleto e os trackers começam a ser enviados.
4. Toque em **CALIBRAR** (contagem de 5 s com voz e vibração, em T-pose de frente para a câmera) e depois calibre no VRChat.

## Recursos

- 6 telas: Início, Calibração, Trackers, Suavização, Avançado, Diagnóstico; português e inglês; assistente inicial.
- CameraX (fila de 1 frame), MediaPipe Pose Landmarker lite/full/heavy com GPU e queda automática para CPU.
- Trackers com bases ortonormais, conversão para o sistema do Unity e Euler na ordem Z, X, Y (documentação do VRChat).
- Filtro One Euro (posição e rotação com slerp), zona morta, rejeição de saltos e previsão leve.
- Anti-afundar: o pé mais baixo sempre no chão e pé parado travado; nada abaixo do chão.
- Calibração: chão, altura, escala, direção (yaw) e origem; alinhamento com mensagem única de `head/rotation`.
- Ferramentas sem PC: modo simulação, teste local (loopback) com frequência em Hz, tracker de teste,
  esqueleto 3D com eixos, gráfico de FPS/latência e botão **Copiar logs**.
- Serviço em primeiro plano, tela ligada, modo econômico.

## Privacidade

Todo o processamento é local. Nenhuma imagem ou vídeo sai do celular; só os pacotes OSC vão para o IP que você digitar.
Sem anúncios e **sem telemetria**: a biblioteca de estatísticas que vem com o MediaPipe é removida e trocada por uma versão vazia.

## Documentação

- [Fase 0: documentação do VRChat, limitações e plano](docs/FASE0.md)
- [Fase 8: gerar e instalar o APK, chave de release](docs/FASE8.md)
- [Relatório final e checklist de testes no celular](docs/RELATORIO.md)

## Compilar (para desenvolvedores)

```
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Requer JDK 17+ e Android SDK com a plataforma 37.2 e as build-tools 37.0.0. Os modelos do MediaPipe são baixados
no build e conferidos por SHA-256.

### Organização do código (`app/src/main/java/com/camfbt/app/`)

| Pacote | O que faz |
|---|---|
| `camera` | CameraX: análise com fila de 1 frame, imagem em pé, distância focal |
| `pose` | MediaPipe Pose Landmarker, índices dos 33 pontos, simulação |
| `trackers` | Pontos → trackers (bases ortonormais), anti-afundar, pipeline |
| `math3d` | Vetores, quaternions, bases, Euler do Unity, conversão de coordenadas |
| `filters` | One Euro (posição e rotação), zona morta, saltos, previsão |
| `calibration` | Cálculo da calibração, armazenamento, voz/bipe/vibração |
| `osc` | Montagem e leitura de pacotes OSC, envio UDP, receptor loopback, endereços do VRChat |
| `diagnostics` | Logs, medidor de Hz, bateria e temperatura |
| `config` | Configurações salvas, validação de IP/porta |
| `service` | Motor de rastreamento e serviço em primeiro plano |
| `ui` | Telas em Jetpack Compose |
