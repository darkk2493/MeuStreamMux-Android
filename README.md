<p align="center"><img src="./logo.svg" alt="MeuStreamMux logo" width="96"></p>

<h1 align="center">MeuStreamMux</h1>

<p align="center">Android v1.6.2 · Local HLS streaming and adaptive audio synchronization</p>

<p align="center">
  <img alt="Node.js runtime" src="https://img.shields.io/badge/Node.js-Runtime-339933?style=flat-square&amp;logo=nodedotjs&amp;logoColor=white">
  <img alt="FFmpeg media processing" src="https://img.shields.io/badge/FFmpeg-Media%20processing-007808?style=flat-square&amp;logo=ffmpeg&amp;logoColor=white">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-16874E?style=flat-square&amp;logo=android&amp;logoColor=white">
  <img alt="License not stated" src="https://img.shields.io/badge/License-Not%20stated-6B7280?style=flat-square">
</p>

<p align="center"><a href="#technical-overview">English</a> · <a href="#visão-geral-técnica">Português (Brasil)</a> · <a href="https://github.com/darkk2493/MeuStreamMux-Android/releases">GitHub Releases</a></p>

## Technical overview

**MeuStreamMux v1.6.2** runs a Node.js server on Android 8.0 or later. FFprobe identifies tracks, durations and frame rates. FFmpeg analyzes speech and packages the selected video and audio as HLS. You can use a player on the same device or another device on your home network.

| Feature | How it works |
| --- | --- |
| **Background discovery** | The first response has a 9.5-second deadline. The server can keep looking for sources and start checking eligible pairs before discovery finishes. Refresh the player’s list if it does not update automatically. |
| **A → B → C queue** | **A** tries the best external match for each video without native or confirmed audio, prioritizing newly eligible 4K video. **B** favors missing providers, formats and releases. **C** checks alternate dubs, videos with native audio and retries. |
| **Reading the list** | Confirmed external tracks appear first, with one per distinct video before alternate dubs. Native tracks are already in the video file. A yellow **Verificar** label means alignment is unconfirmed. A duration difference is not the measured delay. |
| **Adaptive voice detection** | The standard analysis compares five 35-second windows in the 300–3,000 Hz band. The reference is checked first. Decoded silence can trigger a search for later dialogue. Two consecutive timeouts on the same input free the worker for another pair. Conflicting cuts can prevent alignment. |
| **Timing and speed** | The complementary mode adds manual global and per-source offsets while preserving validated speed correction with `atempo`. In absolute mode, a manual adjustment overrides automatic correction. |
| **Playback protection** | Up to two background checks can run without HLS, one during stable direct remux with enough buffer and resources, and none during startup or instability. These limits are independent of the screen count. |
| **Cache and seeking** | The server checks renewed links and file identity before reusing probe data. HLS segments use private app storage. Direct remux prioritizes video stream copy. Compatible players can read the total duration when known. Seeking depends on the source, keyframes and player. |

## Quick installation

1. Download the [v1.6.2 universal preview APK](https://github.com/darkk2493/MeuStreamMux-Android/releases/tag/v1.6.2-preview) for ARM64 or ARMv7. To update an existing installation, match its package ID and signing key.
2. On the Android host, select **Ligar Servidor** and **Abrir configurações**. In the **Obsidian & Emerald** panel, add your manifest URLs under **Fontes**, test active sources and save. Use **Qualidade** for resolution, language and audio timing.
3. In **TV e Links**, copy the local link for the same device or use the network link or QR code for another player. Keep these links private. This tab also supports JSON export and import, including pasted JSON. **Sistema** shows diagnostics and cache usage.
4. Keep the host running. For Fire TV Stick, follow the panel recommendation and run the [Windows server](https://github.com/darkk2493/MeuStreamMux-Windows) on a PC, using the Stick for playback.

## Ecosystem and community forks

| Project | Role |
| --- | --- |
| [NuvioMux-TV](https://github.com/darkk2493/NuvioMux-TV) | Playback client for Android TV and Fire TV. |
| [MeuStreamMux-Windows](https://github.com/darkk2493/MeuStreamMux-Windows) | Desktop edition of the media engine for Windows. |
| [raphaelfuchter/MeuStreamMux-Docker](https://github.com/raphaelfuchter/MeuStreamMux-Docker) | Community-maintained Docker/Linux fork. |

## Visão geral técnica

O **MeuStreamMux v1.6.2** executa um servidor Node.js no Android 8.0 ou superior. O FFprobe identifica faixas, durações e taxas de quadros. O FFmpeg analisa a fala e entrega o vídeo e o áudio selecionados por HLS. O player pode estar no próprio aparelho ou em outro dispositivo da rede doméstica.

| Recurso | Como funciona |
| --- | --- |
| **Busca em segundo plano** | A primeira resposta tem prazo de 9,5 segundos. O servidor pode continuar buscando fontes e iniciar a análise dos pares elegíveis antes de a busca terminar. Atualize a lista do player se ela não mudar sozinha. |
| **Fila A → B → C** | **A** testa a melhor externa por vídeo sem áudio nativo ou confirmado e prioriza novos 4K elegíveis. **B** busca variedade de provedores, formatos e edições. **C** verifica dublagens alternativas, vídeos com nativo e retentativas. |
| **Leitura da lista** | As externas confirmadas aparecem primeiro, uma por vídeo distinto antes das alternativas. O áudio nativo já faz parte do arquivo. O aviso amarelo **Verificar** indica sincronia pendente. A diferença de duração não representa o atraso medido. |
| **Detecção vocal adaptativa** | A análise padrão compara cinco janelas de 35 segundos entre 300 e 3.000 Hz. A referência é verificada primeiro. Silêncio decodificado pode levar à busca de fala mais adiante. Dois timeouts seguidos na mesma entrada liberam a vaga para outro par. Cortes conflitantes podem impedir a confirmação. |
| **Atraso e velocidade** | O modo complementar soma os ajustes manuais global e por fonte e preserva a correção de velocidade validada com `atempo`. No modo absoluto, o ajuste manual substitui a correção automática. |
| **Proteção da reprodução** | O servidor permite até duas análises em segundo plano sem HLS, uma durante remux direto estável com reserva e recursos suficientes e nenhuma na abertura ou sob instabilidade. Esses limites são independentes do número de telas. |
| **Cache e navegação** | O servidor verifica links renovados e a identidade do arquivo antes de reutilizar sondagens. Os segmentos HLS ficam na pasta privada do app. O remux direto prioriza copiar o vídeo. Players compatíveis recebem a duração total quando disponível. A navegação depende da fonte, dos quadros-chave e do player. |

## Instalação rápida

1. Baixe o [APK universal da prévia v1.6.2](https://github.com/darkk2493/MeuStreamMux-Android/releases/tag/v1.6.2-preview) para ARM64 ou ARMv7. Para atualizar uma instalação, mantenha o mesmo identificador de pacote e a mesma assinatura.
2. No aparelho Android que será o servidor, toque em **Ligar Servidor** e **Abrir configurações**. Em **Fontes** no painel **Obsidian & Emerald**, adicione os manifests, teste as fontes ativas e salve. Em **Qualidade**, ajuste resolução, idioma e sincronia.
3. Em **TV e Links**, copie o link local para o próprio aparelho ou use o link de rede ou QR Code para outro player. Mantenha esses dados privados. A aba também permite exportar e importar JSON, inclusive colando o texto. **Sistema** mostra diagnósticos e uso do cache.
4. Mantenha o servidor ligado. Para o Fire TV Stick, siga a recomendação do painel e rode o [servidor Windows](https://github.com/darkk2493/MeuStreamMux-Windows) no PC, usando o Stick para reprodução.

## Build

O workflow [Build Android APK](./.github/workflows/build-apk.yml) gera APKs `universal` (ARM64 e ARMv7) ou `arm64-v8a`. Use **Actions → Build Android APK → Run workflow**. O canal padrão `preview` usa o pacote `com.meustreammux.android.preview`. O canal `release` usa o pacote `com.meustreammux.android` e exige a assinatura do mantenedor. Para atualizar uma instalação existente, mantenha o mesmo ID de pacote e a mesma assinatura.

A execução manual de `preview` universal na `main` publica a prévia. O envio da tag `v1.6.2` aciona a distribuição oficial.

Para compilar localmente no Linux, use JDK 17, Android SDK 34, Gradle 8.7, APT, GnuPG, Python 3.10+, binutils e patchelf. Os comandos abaixo geram um APK de teste universal.

```bash
bash scripts/fetch-runtime.sh universal
gradle :app:assembleDebug -PmuxAbi=universal
```

## Licença e créditos

A licença do projeto não está declarada nesta cópia do repositório. Os avisos de licença das dependências empacotadas são incluídos no APK.

Criado e mantido por [VitalDev (@darkk2493)](https://github.com/darkk2493).
