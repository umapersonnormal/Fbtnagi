# CamFBT

App Android de Full Body Tracking por câmera para o VRChat, enviando trackers por OSC via Wi-Fi.

**Estado atual: Fase 1** (teste de envio OSC e loopback). Ainda não usa a câmera.

## Baixar o APK no celular

Abra no navegador do celular:

https://github.com/umapersonnormal/Fbtnagi/releases/latest

e toque em **CamFBT-debug.apk** (em "Assets").

## Documentação do projeto

- [Fase 0: documentação do VRChat, limitações e plano](docs/FASE0.md)

## Privacidade

Todo o processamento é local. Nenhum vídeo ou dado sai do celular, exceto os pacotes OSC
que você mesmo manda para o IP que digitar. Sem anúncios e sem telemetria.

## Compilar (para desenvolvedores)

```
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Requer JDK 17+ e Android SDK com a plataforma 37.2 e as build-tools 37.0.0.
