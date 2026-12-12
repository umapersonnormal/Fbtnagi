# CamFBT — Fase 0: documentação, limitações, ferramentas e plano

Data: 12/12/2026

---

## 1. O que a documentação oficial do VRChat diz

Li as páginas oficiais completas:

- **OSC Trackers**: https://docs.vrchat.com/docs/osc-trackers (atualizada em 13/11/2025)
- **OSC Overview**: https://docs.vrchat.com/docs/osc-overview (atualizada em 13/11/2025)

### 1.1 Confirmado pela documentação (citações traduzidas)

| Item | O que a doc diz | Como o CamFBT vai usar |
|---|---|---|
| Endereços | `/tracking/trackers/1/position` e `/tracking/trackers/1/rotation`, e assim por diante até `8`. Também `/tracking/trackers/head/position` e `/tracking/trackers/head/rotation`. | Exatamente esses endereços. Não existe tracker `0`. |
| Tipo dos argumentos | "Cada endereço aceita um Vector3 na forma de **3 floats (X,Y,Z)**." | Cada mensagem OSC terá a etiqueta de tipo `,fff` (3 floats de 32 bits, big-endian). |
| O que significam | "Posições no **espaço do mundo** e **ângulos de Euler**." | Posição = onde o tracker está; rotação = para onde ele aponta. |
| Unidade da posição | "Escala em que **1.0 = 1 metro** no mundo real. O app provavelmente precisa que o usuário informe a altura real." | Metros; vamos pedir sua altura e escalar o corpo. |
| Unidade da rotação | "Ângulos de Euler em **graus**." | Graus (não radianos). |
| Ordem de Euler | "Aplicados na ordem **Z, X, Y** para produzir um quaternion." | Mesma convenção do `Quaternion.Euler` do Unity. Faremos teste unitário dessa conversão. |
| Sistema de coordenadas | "Sistema do Unity, **+Y para cima**, **mão esquerda**." | Converteremos do sistema do MediaPipe (Y para baixo) para esse. |
| Máximo de trackers | "Até **8 trackers**: quadril, peito, 2 pés, 2 joelhos, 2 cotovelos (braço)." | Nossos 6 trackers + 2 cotovelos opcionais = 8. Cabe exatamente. |
| Recomendação | "**Nem sempre é melhor enviar os 8!** Pode funcionar melhor enviando só pés e quadril." | Padrão do app: **quadril + 2 pés ligados**; peito, joelhos e cotovelos desligados até você testar. |
| Porta de entrada | "O VRChat **recebe na porta 9000** e **envia na 9001**." Pode ser trocado com `--osc=entrada:IP:saída`. | O app envia para a porta 9000 (configurável). O app **não precisa** ouvir a 9001. |
| Ativar | "Ative o OSC no **Action Menu** (menu radial) em **OSC > Enabled**." | Vai no assistente de primeira execução. |
| Head position | "Todo o espaço dos trackers OSC é deslocado para que `head/position` coincida com o osso da cabeça do avatar (raiz da cabeça, não os olhos). Alinhado a cada frame, sem suavização." | Opção "Enviar cabeça (posição)": faz o VRChat "grudar" nosso espaço no seu headset. Isso resolve o problema de a câmera não saber onde fica o centro do quarto. |
| Head rotation | "Usado para alinhar o **yaw** (giro horizontal). (0,0,0) = olhando para frente. Se chegar **uma única mensagem** (nenhuma outra em 300 ms), o VRChat faz **alinhamento instantâneo uma vez**. Se for contínuo, ele interpola devagar e há um **timeout de 10 s**." | Na calibração do app enviaremos **uma única** mensagem `head/rotation = (0,0,0)` (você estará de frente para a câmera). Isso alinha o "para frente". |
| Botão Auto-center | "Acha os 2 trackers mais baixos e centraliza o ponto médio sob a cabeça. Clicar de novo alterna frente/trás." A própria doc avisa: **"esta seção está desatualizada"**. | Vou citar no guia, mas **não confio** nele; vamos testar. |
| Depuração | "Modelo de tracker 'Tracker: System' nunca some, mesmo depois da calibração." | Instrução no assistente: use isso para ver se os trackers chegam. |

### 1.2 O que a documentação NÃO diz (aqui eu "não tenho certeza")

| Dúvida | Situação | Teste que vamos fazer |
|---|---|---|
| Funciona no **Quest standalone (sem cabo)**? | A doc não fala. Ferramentas da comunidade (SlimeVR, apps de câmera de celular) dizem que funciona digitando o IP do Quest. **Não confirmado oficialmente.** | Botão "Enviar tracker de teste" com o modelo "Tracker: System" ligado no VRChat. Se a bolinha/modelo aparecer, funciona. |
| Funciona em **PCVR (SteamVR / Quest Link / Air Link)**? | A doc diz que "funciona de forma parecida com os trackers do SteamVR". Muito provável que sim. | Mesmo teste acima, usando o IP do PC. |
| Funciona no **modo desktop (sem óculos)**? | A doc não fala. **Não tenho certeza**; acredito que não, porque o FBT do VRChat precisa do modo VR. | Mesmo teste no modo desktop. Vamos anotar o resultado. |
| **Qual número é qual parte do corpo** (1 = quadril?) | A doc **não** define números para partes do corpo. Pelo que se sabe da comunidade, o VRChat decide qual tracker é qual **na hora da calibração de FBT**, pela proximidade com os ossos do avatar (como acontece com trackers do SteamVR). **Não tenho certeza.** | Convenção do app: 1 = quadril, 2 = peito, 3 = pé esq., 4 = pé dir., 5 = joelho esq., 6 = joelho dir., 7 = cotovelo esq., 8 = cotovelo dir. Teste: calibrar e conferir no espelho se cada parte segue a perna certa. |
| **Frequência recomendada** de envio | Não diz. | O app envia de 30 a 60 Hz (configurável). |
| **Timeout** dos trackers do corpo | Só cita timeout de 10 s para a cabeça. | Teste: parar o envio e ver depois de quanto tempo os trackers somem no VRChat. |
| **Bundles OSC** (vários valores num pacote) | Não fala. | Vamos enviar **mensagens simples** (uma por endereço), que é o formato mais seguro. |

---

## 2. Limitações de rastrear com UMA câmera (em linguagem simples)

Um tracker físico (Vive, SlimeVR) mede o próprio movimento. Uma câmera só **vê uma foto plana** e a inteligência artificial **adivinha** onde estão suas juntas em 3D. Isso nunca vai ter a precisão de um tracker físico. Abaixo, cada problema e o que o app faz.

| Problema | O que acontece | O que o CamFBT faz para diminuir |
|---|---|---|
| **Profundidade imprecisa** | A câmera vê bem esquerda/direita e cima/baixo, mas mal "para frente/para trás" (distância até a câmera). Chutar para frente pode parecer pouco no avatar. | Usamos os *world landmarks* do MediaPipe (estimativa em metros), escalados pela sua altura; filtro One Euro mais forte só no eixo de profundidade; enviar poucos trackers (pés e quadril) para o IK do VRChat compensar, como a própria doc recomenda. |
| **Pés escondidos** | Se uma perna passa na frente da outra, ou o pé sai da imagem, a IA perde o ponto. | Cada ponto tem uma "visibilidade". Abaixo de um limite (configurável), o app **segura a última posição boa** e reduz a confiança aos poucos, em vez de mandar um pé "voando". |
| **Confusão esquerda/direita** | De costas ou de lado, a IA pode trocar as pernas. Na câmera frontal, a imagem também é espelhada. | Opções "espelhar" e "inverter esquerda/direita"; checagem de coerência (o pé esquerdo deve ficar do lado do quadril esquerdo); tela de Diagnóstico para você conferir "levantei a perna direita, subiu a direita". Recomendação: ficar **de frente** para a câmera. |
| **Tremedeira (jitter)** | Mesmo parado, os pontos tremem alguns centímetros entre um frame e outro. | Filtro One Euro (suaviza parado, responde rápido em movimento), zona morta pequena, rejeição de saltos impossíveis e slerp nas rotações. |
| **Avatar afundando / pés deslizando** | Erro de altura faz o avatar parecer ajoelhado no chão ou flutuando. | Detecção de pé no chão (pé baixo e parado = trava no chão calibrado); nenhum tracker pode ficar abaixo do chão; tratamento especial de agachar/sentar. |
| **Atraso (latência)** | Câmera (~33 ms) + IA (20 a 60 ms) + filtro + Wi-Fi + VRChat. | Fila de 1 frame (descarta frames velhos), previsão leve de movimento, envio em thread própria. Meta abaixo de 100 ms, **mas não garanto**: depende do seu celular. |
| **Rotação dos pés e do quadril** | Girar o pé ou o quadril é difícil de ver numa foto. | Rotação calculada a partir de 3 pontos (calcanhar, ponta, tornozelo). Ainda assim, giros finos podem sair errados. |
| **Iluminação, roupa, fundo** | Pouca luz ou roupa da cor do fundo atrapalham muito a IA. | Dicas de posicionamento no app e aviso quando a visibilidade média cair. |
| **Celular esquentando** | IA rodando sem parar aquece e o Android reduz a velocidade. | Modo econômico (modelo lite, menos FPS) e aviso de temperatura. |
| **Tela precisa ficar ligada** | O Android não deixa um app usar a câmera em segundo plano de forma confiável. | Tela fica ligada enquanto rastreia (dá para baixar o brilho); serviço com notificação para o envio não ser morto. Se você sair do app, a câmera para. |

---

## 3. Ferramentas neste ambiente (o que eu consigo e o que não consigo)

| Ferramenta | Situação | O que significa |
|---|---|---|
| Java 21 (JDK) | Instalado | Consigo rodar o Gradle. |
| Gradle 8.14.3 | Instalado | Consigo compilar. |
| keytool | Instalado | Consigo criar uma chave de assinatura. |
| Android SDK (aapt2, apksigner, android.jar) | Não estava instalado. **Liberei o site dl.google.com** neste ambiente e confirmei que ele baixa. Vou instalar na Fase 1. | Consigo compilar o APK aqui, rodar os testes unitários, o lint, o `apksigner verify` e o `aapt2 dump badging`. |
| Emulador Android | **Não funciona aqui** (este computador na nuvem não tem aceleração de virtualização, `/dev/kvm`). | Não consigo abrir o app num Android de mentira aqui. Vou tentar rodar o emulador **no GitHub Actions** (lá costuma ter aceleração). |
| Câmera real, Wi-Fi da sua casa, VRChat | Não tenho | Teste da câmera, do esqueleto, da rede e do VRChat **só você consegue fazer no celular**. |
| GitHub | Seu repositório `umapersonnormal/Fbtnagi` existe, é **público**, está vazio e eu tenho permissão de envio. | Posso enviar o código. Observação: algumas consultas do GitHub Actions são **bloqueadas** para mim; não tenho certeza se consigo ler os logs dos builds na nuvem. Vou testar na Fase 1. |

**Resumo honesto:**
- **Eu consigo testar de verdade:** compilação, testes unitários (matemática, filtros, montagem dos pacotes OSC e um teste que envia e recebe UDP em 127.0.0.1), lint, assinatura e o conteúdo do APK (nome do pacote, versões, permissões, ABIs).
- **Fica para você no celular:** abrir o app, câmera, esqueleto, desempenho, temperatura, Wi-Fi e VRChat. Para facilitar, o app terá o **Teste local (loopback)**, o **modo simulação** e o botão **copiar logs**.

---

## 4. Como o APK vai chegar no seu celular

Você **já tem** conta no GitHub e o repositório criado, então não precisa criar nada.

- **Opção A (recomendada):** a cada envio de código, o **GitHub Actions** compila o APK na nuvem e o publica na página **Releases** do seu repositório. No celular, você abre o link da página, toca no arquivo `.apk` e instala. Funciona mesmo quando eu não estiver ativo.
- **Opção B (junto com a A):** eu compilo aqui e te mando o arquivo `.apk` direto nesta conversa, depois de passar nos testes.
- **Opção C:** Android Studio num computador, só se você pedir.

**Atenção sobre a chave de assinatura (Fase 8):** como seu repositório é **público**, a chave do APK de release **nunca** pode ir para o repositório. Ela fica guardada nos "Secrets" do GitHub, que você mesmo cadastra pelo navegador do celular (vou explicar tela por tela na Fase 8). Se a chave se perder, você não consegue mais atualizar o app instalado; teria que desinstalar e instalar de novo.

---

## 5. Plano técnico

### 5.1 Pilha
Kotlin, Gradle Kotlin DSL, Jetpack Compose (tema escuro), CameraX, MediaPipe Tasks Vision (Pose Landmarker lite/full/heavy, com GPU quando disponível), OSC próprio sobre `DatagramSocket` (é simples, cerca de 100 linhas, e assim não dependemos de biblioteca externa). minSdk 26, targetSdk = a API estável mais recente que o SDK oferecer (o índice do SDK mostra até a 37 hoje; vou escolher e confirmar na Fase 1, ao instalar), ABIs arm64-v8a e armeabi-v7a.

**Permissões:** `CAMERA`, `INTERNET`, `WAKE_LOCK` (manter o envio vivo), `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CAMERA` (exigidas pelo Android 9+ e 14+ para o serviço com notificação), `POST_NOTIFICATIONS` (Android 13+, para mostrar a notificação do serviço), `VIBRATE` (aviso de calibração). **Não** vamos usar `ACCESS_WIFI_STATE`: não precisamos dela para enviar UDP. As permissões extras vêm de pedidos seus (serviço em segundo plano e vibração). Vou justificar cada uma no relatório final.

### 5.2 Módulos (pacotes Kotlin)
`camera`, `pose`, `trackers`, `math3d`, `filters`, `calibration`, `osc`, `diagnostics`, `config`, `ui`.

### 5.3 Conversão de coordenadas (plano, será testado)
- **MediaPipe world landmarks:** metros, origem no meio dos quadris, X para a direita da imagem, **Y para baixo**, Z = profundidade (menor = mais perto da câmera).
- **VRChat/Unity:** metros, **Y para cima**, mão esquerda, Z para frente.
- Conversão base: `x_u = ±x_mp` (depende de espelhar), `y_u = -y_mp`, `z_u = ±z_mp`; depois giramos para o "para frente" calibrado e somamos a altura do chão. O sinal exato será confirmado pela tela de Diagnóstico ("levante a perna direita") e por testes unitários.
- **Rotação:** guardada como quaternion, filtrada com slerp, convertida para Euler (graus, ordem Z-X-Y do Unity) **só na hora de enviar**. Teste unitário: Euler → quaternion → Euler tem que voltar igual, e conferido contra matrizes calculadas à mão.

### 5.4 Fases
| Fase | Entrega |
|---|---|
| 1 | Projeto que instala + botão que envia 1 pacote OSC + receptor loopback mostrando o pacote. Instalação do SDK aqui, workflow do GitHub Actions publicando o APK. |
| 2 | Câmera + MediaPipe + esqueleto desenhado. |
| 3 | Cálculo dos trackers + Diagnóstico + envio real ao VRChat + "Enviar tracker de teste". |
| 4 | One Euro, anti-afundar, zona morta, rejeição de saltos e previsão. |
| 5 | Calibração com contagem regressiva, voz e vibração. |
| 6 | Interface completa, PT-BR/EN, assistente, serviço, modo econômico. |
| 7 | Testes unitários completos, otimização e correções. |
| 8 | APK debug + release assinado. |
| 9 | Validação e relatório final. |

---

## 6. Perguntas (respostas mudam escolhas importantes)

1. **Modelo do celular e versão do Android?** (Ex.: "Samsung A54, Android 14". Fica em Configurações > Sobre o telefone.)
2. **Onde você joga VRChat?** (a) Quest sem cabo (app do próprio Quest); (b) Quest com cabo ou Air Link, rodando no PC; (c) PC com outro óculos (SteamVR).
3. **Seu Wi-Fi é 5 GHz?** E o celular e o Quest/PC estão na **mesma** rede? (Redes de "convidados" e algumas redes de faculdade bloqueiam aparelhos de se falarem.)
4. **Sua altura** (em cm), para a escala inicial.
5. **Onde o celular vai ficar:** num tripé/apoio em pé, ou encostado em algum lugar? E qual câmera você prefere usar, **traseira** (melhor qualidade) ou **frontal** (dá para ver a tela)?

**Suposições se você não responder:** celular intermediário com Android 10 ou mais novo; VRChat no Quest sem cabo; Wi-Fi 5 GHz na mesma rede; altura 1,70 m; celular em pé num apoio na altura da cintura, a 2 a 3 m de distância, usando a câmera traseira.
