<p align="center"><img src="./logo.svg" alt="Logo do MeuStreamMux" width="96"></p>

<h1 align="center">MeuStreamMux Android</h1>

<p align="center">Servidor local de vídeo e áudio PT-BR para o Nuvio.<br>Aplicativo oficial criado e mantido por <a href="https://github.com/darkk2493">VitalDev (@darkk2493)</a>.</p>

<p align="center">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-34a853?style=flat-square">
  <img alt="ARM64 e ARMv7 de 32 bits no APK universal" src="https://img.shields.io/badge/Universal-ARM64%20%2B%20ARMv7%20(32--bit)-2563eb?style=flat-square">
  <img alt="Android TV e Fire TV" src="https://img.shields.io/badge/TV-Android%20TV%20%7C%20Fire%20TV-ea580c?style=flat-square">
  <img alt="Node.js e FFmpeg embutidos" src="https://img.shields.io/badge/Motor-Node.js%20%2B%20FFmpeg-15803d?style=flat-square">
  <img alt="4K HDR10 e Dolby Vision híbrido" src="https://img.shields.io/badge/4K-HDR10%20%7C%20DV%20h%C3%ADbrido-7c3aed?style=flat-square">
  <img alt="Remux direto, sem recodificar o vídeo" src="https://img.shields.io/badge/Remux%20direto-Zero%20CPU%20de%20recodifica%C3%A7%C3%A3o%20de%20v%C3%ADdeo-0891b2?style=flat-square">
</p>

O MeuStreamMux combina vídeo 4K HDR ou 1080p com uma dublagem PT-BR compatível e entrega o resultado em HLS ao Nuvio. O motor roda no próprio aparelho Android e também pode servir outros dispositivos na rede local. A qualidade final depende da fonte, do player e dos codecs que o aparelho consegue decodificar.

## Instalação rápida · v1.2.0

> [!TIP]
> **Fire TV, Google TV e TV Box · Downloader (AFTVnews)**  
> **Código Downloader: `5098651`** · espaço reservado para o código oficial.  
> Enquanto o código não for divulgado, use a página de [Releases do MeuStreamMux-Android](https://github.com/darkk2493/MeuStreamMux-Android/releases) para localizar o APK oficial da v1.2.0.

**Na TV ou TV Box**

1. Instale **Downloader by AFTVnews** pela loja do aparelho, se disponível.
2. No Downloader, abra o link do APK oficial da v1.2.0. Use o APK **universal** se tiver dúvida sobre a arquitetura ou se o aparelho rodar Android de 32 bits. A opção **ARM64** serve para sistemas Android de 64 bits.
3. Quando o Android pedir autorização para instalar o APK, permita a instalação por essa fonte e conclua. Abra **MeuStreamMux** na tela de aplicativos.

**No celular Android**

1. Baixe o APK oficial da v1.2.0 na página de Releases. Escolha **universal** se tiver dúvida.
2. Abra o arquivo baixado, autorize a instalação pelo navegador ou gerenciador de arquivos quando solicitado e conclua.
3. Abra o app, toque em **Ligar Servidor** e, quando a porta 7000 estiver ativa, abra o **Painel de Configurações**. Permita notificações se quiser acompanhar o serviço e poder pará-lo pela notificação.

Para manter os links salvos ao atualizar, escolha o mesmo canal da instalação anterior, oficial ou preview. A atualização exige o mesmo ID de pacote e a mesma assinatura.

## Como funciona por dentro

```mermaid
flowchart LR
    A["Vídeo 4K HDR ou 1080p + áudio PT-BR / ES-LAT / EN"] --> B["Sondagem FFprobe · cache de 24 h"]
    B --> C["Sincronização e travamento de PTS"]
    C --> D["Remux direto HLS · vídeo sem recodificação"]
    D --> E["Nuvio no celular ou Smart TV · Wi-Fi / LAN"]
```

O FFprobe verifica as faixas e a duração. A auto-sincronia reaproveita ajustes validados e pode comparar cinco trechos de áudio quando necessário. O remux direto evita recodificar o vídeo. A sondagem, o processamento de áudio e a geração de HLS ainda usam CPU.

## Recursos principais

- **Seletor de Idioma Preferido.** Escolha **Português (PT-BR)**, **Español Latino (ES-LAT)**, **Inglês (EN)** ou **Todos os idiomas**. PT-BR é o padrão. Os modos exclusivos entregam uma faixa. **Todos os idiomas** oferece o áudio pareado e as demais faixas disponíveis no vídeo original em rendições HLS separadas.

## Dois modos de uso

| Modo | Como conectar o Nuvio |
|---|---|
| **Servidor e Nuvio no mesmo aparelho** | Ligue o servidor e toque em **Copiar Link Local (127.0.0.1)**. No Nuvio do mesmo aparelho, abra **Configurações → Addons** e adicione o manifesto pela URL. |
| **Celular Android como servidor para a TV** | Ligue o servidor no celular e toque em **Copiar Link de Rede (Wi-Fi)**. Adicione esse link no Nuvio da TV. Os dois aparelhos devem estar na mesma rede e o servidor deve continuar ativo no celular. |

O serviço roda em primeiro plano com notificação persistente. Use **Desligar Servidor** no app ou **Parar Servidor** na notificação. O ajuste de bateria é opcional, e o comportamento em segundo plano depende do aparelho.

## Configuração prática das fontes

1. **Prepare os addons de vídeo.** Deixe todas as qualidades disponíveis no addon e ative **Somente em cache** e **Desduplicar**, quando houver essas opções. O MeuStreamMux seleciona vídeo elegível em **4K ou 1080p**.
2. **Cadastre vídeo e áudio.** Em **Fontes e Pareamento**, cole os links `manifest.json`. Inclua uma fonte com áudio PT-BR. Use **Testar fontes ativas** para verificar as respostas. Mantenha os links privados, pois podem conter credenciais.
3. **Ajuste a reprodução.** Em **Qualidade e Áudio**, mantenha **Forçar Remux Direto** ligado para reduzir a carga no aparelho. Escolha o idioma exclusivo desejado ou **Todos os idiomas** para listar também áudio original e legendas compatíveis, quando disponíveis.
4. **Salve e teste.** Clique em **Salvar Configurações**, adicione o manifesto no Nuvio e abra um título. A resposta inicial tem prazo de 15 segundos. Se a busca continuar em segundo plano, atualize a lista após o aviso de conclusão.

**Séries antigas:** mantenha opções 1080p e mais de uma fonte PT-BR. Vinhetas, recapitulações e edições diferentes podem afetar a sincronia. Se houver marca de diferença de duração ou atraso na fala, experimente outro par antes de aplicar um ajuste manual.

**TV Box com pouca memória:** comece com uma reprodução de cada vez e um perfil 1080p se a rede ou o aparelho engasgar em 4K. Prefira remux direto para reduzir a carga. O modo VOD sob demanda, disponível com remux direto desativado e duração conhecida, permite uma barra de progresso mais completa e pode exigir recodificação de vídeo. O motor protege uma reserva de espaço interno e limpa sessões inativas.

## Build pelo GitHub Actions

Use **Actions → Build Android APK → Run workflow**. O APK universal inclui arm64-v8a e armeabi-v7a por padrão. Selecione `arm64-v8a` para um APK menor.

| Opção | Assinatura e pacote | Artefato universal |
|---|---|---|
| `preview` (padrão) | Keystore de teste versionada, pacote `com.meustreammux.android.preview`. Funciona em forks sem secrets. | `MeuStreamMux-v1.2.0-universal-preview.apk` |
| `release` | Keystore privada do mantenedor, pacote `com.meustreammux.android`. | `MeuStreamMux-v1.2.0-universal.apk` |

A chave do preview é pública e serve a instalações de teste. Preserve o arquivo `app/signing/preview.p12` para atualizar previas existentes. O workflow verifica a assinatura e a impressão digital desse certificado. Um release oficial requer os secrets `MUX_RELEASE_KEYSTORE_BASE64`, `MUX_RELEASE_STORE_PASSWORD`, `MUX_RELEASE_KEY_ALIAS` e `MUX_RELEASE_KEY_PASSWORD`. Use a mesma chave em todos os releases e mantenha o `versionCode` crescente. A v1.2.0 usa 10403 para atualizar a v1.1.0 (10402). O workflow verifica o certificado e gera o SHA-256 do APK.

Para atualizar uma instalação já existente sem perder os links, o APK precisa ter o mesmo ID de pacote e a mesma assinatura da instalação anterior. Builds antigos feitos com a chave de debug temporária do GitHub só aceitam atualização por cima se essa chave original estiver disponível. O preview tem ID diferente e pode coexistir, mas começa com sua própria configuração.

O workflow baixa os pacotes do Termux Main com verificação do índice APT e empacota as dependências ELF. Os avisos encontrados nos pacotes são incluídos no APK. Para build local no Linux, use JDK 17, SDK 34, Gradle 8.7, APT, GnuPG, Python 3.10+, binutils e patchelf. Rode `bash scripts/fetch-runtime.sh arm64-v8a` e `gradle :app:assembleDebug -PmuxAbi=arm64-v8a`. Para universal, passe `universal` ao script e `-PmuxAbi=universal` ao Gradle.

## Créditos

Criado e mantido por [**VitalDev (@darkk2493)**](https://github.com/darkk2493). Veja também o [MeuStreamMux para Windows](https://github.com/darkk2493/MeuStreamMux-Windows) e o fork comunitário [MeuStreamMux-Docker](https://github.com/raphaelfuchter/MeuStreamMux-Docker), de raphaelfuchter (RF177).
