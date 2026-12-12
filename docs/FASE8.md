# CamFBT — Fase 8: gerar e instalar o APK

## As 3 opções de compilação

| Opção | Como funciona | Situação |
|---|---|---|
| **A (recomendada)** GitHub Actions | A cada envio de código, o GitHub compila, testa (inclusive num Android de teste) e publica o APK na página **Releases**. | **Funcionando** no seu repositório `umapersonnormal/Fbtnagi`. |
| **B** Compilar no ambiente do Claude | Compilo aqui (Android SDK instalado) e mando o arquivo na conversa. | **Funcionando** (é assim que eu testo antes de enviar). |
| **C** Android Studio num computador | Só se você quiser. Abra a pasta do projeto no Android Studio e use *Build > Build APK(s)*. | Não necessária. |

## Tipos de APK

- **CamFBT-debug.apk**: assinado com uma chave de *teste* que fica no repositório de propósito (não é segredo).
  Sai em todo build. É o mais simples para testar.
- **CamFBT-release.apk**: menor e mais rápido (R8 encolhe o código), assinado com a **sua chave secreta**.
  O GitHub só gera se você configurar os *Secrets* (abaixo). Eu também gerei um aqui e te enviei.

> **Importante:** um APK com assinatura diferente **não instala por cima** do outro. Se for trocar do debug
> para o release (ou o contrário), **desinstale o CamFBT antes**. Escolha um tipo e fique com ele.

Comandos usados (para quem tiver computador):

```
./gradlew assembleDebug      # APK de debug
./gradlew assembleRelease    # APK de release (precisa de keystore.properties ou das variáveis CAMFBT_*)
```

## Como instalar no celular (Galaxy S24 FE, Android 17)

1. No navegador do celular, abra **https://github.com/umapersonnormal/Fbtnagi/releases/latest**.
2. Desça até **Assets** e toque em **CamFBT-debug.apk** (ou CamFBT-release.apk).
3. Se o navegador avisar que o arquivo pode ser perigoso, toque em **Baixar mesmo assim**.
4. Abra o arquivo baixado (notificação de download, ou **Meus Arquivos > Downloads**).
5. Se aparecer *"Por segurança, seu telefone não tem permissão para instalar apps desconhecidos desta fonte"*:
   toque em **Configurações**, ative **Permitir desta fonte**, volte e toque em **Instalar**.
6. Se o **Play Protect** avisar, toque em **Mais detalhes > Instalar mesmo assim**.

**Para desfazer a permissão depois:** Configurações > Aplicativos > ⋮ (canto superior) > **Acesso especial** >
**Instalar aplicativos desconhecidos** > o navegador que você usou > desativar.

**Atualizar:** baixe o APK novo da mesma página e instale por cima (as configurações são mantidas).

> Não tenho certeza de como a "verificação de desenvolvedor" que o Google começou a aplicar no Brasil em 2026
> aparece no Android 17. Se a instalação for bloqueada com uma mensagem sobre desenvolvedor não verificado,
> me mande a mensagem exata (ou uma foto da tela).

## A chave secreta de release

Eu criei a chave `camfbt-release.jks` (RSA 4096 bits, validade de ~68 anos) e te enviei junto com o arquivo
`LEIA-ME-CHAVE.txt`, que tem a senha. **Ela não está no repositório** (o repositório é público).

- **Perder a chave ou a senha** = não dá mais para atualizar o app instalado com ela (precisa desinstalar e instalar de novo).
- **Vazar a chave e a senha** = alguém poderia criar um "CamFBT falso" que o seu celular aceitaria como atualização.
- Guarde em pelo menos 2 lugares privados: Google Drive (pasta privada), gerenciador de senhas, pendrive.

### Fazer o GitHub gerar o release assinado (opcional)

No navegador do celular, no GitHub:

1. Abra o repositório **Fbtnagi** > **Settings** (engrenagem; no celular pode estar no menu "...").
2. **Secrets and variables > Actions > New repository secret**.
3. Crie 4 segredos (o nome tem que ser exatamente este):

| Nome | Valor |
|---|---|
| `CAMFBT_KEYSTORE_BASE64` | todo o texto do arquivo `camfbt-release.jks.base64.txt` |
| `CAMFBT_KEYSTORE_PASSWORD` | a senha do `LEIA-ME-CHAVE.txt` |
| `CAMFBT_KEY_ALIAS` | `camfbt` |
| `CAMFBT_KEY_PASSWORD` | a mesma senha |

No próximo build, a página Releases terá também o **CamFBT-release.apk**.

## Regras do R8 (encolhedor) e o MediaPipe

O R8 apaga e renomeia classes que "parecem" não usadas. O MediaPipe é chamado pelo código nativo (C++) e usa
protobuf por reflexão, então o arquivo `app/proguard-rules.pro` manda manter essas classes. Isso é testado
automaticamente: o GitHub instala o APK de **release** num emulador, liga a câmera virtual e confere que o
MediaPipe carrega o modelo sem travar.

## Privacidade: telemetria do MediaPipe bloqueada

O MediaPipe 1.3.0 traz uma biblioteca (`com.google.android.datatransport`) que envia estatísticas de uso ao Google
(nome da tarefa, aparelho, desempenho). Ela é **removida** no build e trocada por uma versão vazia
(`app/src/main/java/com/google/android/datatransport/`) que descarta tudo. A tela **Avançado > Privacidade** mostra
quantos eventos foram descartados.
