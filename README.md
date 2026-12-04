# MeuStreamMux-Android · v1.2.0

App Kotlin para celular, Android TV e TV Box, com motor MeuStreamMux 1.5.0. SDK mínimo 26 e alvo 34.

## Build pelo GitHub Actions

Use **Actions → Build Android APK → Run workflow**. O APK universal inclui arm64-v8a e armeabi-v7a por padrão. Selecione `arm64-v8a` para um APK menor.

| Opção | Assinatura e pacote | Artefato universal |
|---|---|---|
| `preview` (padrão) | Keystore de teste versionada, pacote `com.meustreammux.android.preview`. Funciona em forks sem secrets. | `MeuStreamMux-v1.2.0-universal-preview.apk` |
| `release` | Keystore privada do mantenedor, pacote `com.meustreammux.android`. | `MeuStreamMux-v1.2.0-universal.apk` |

A chave do preview é pública e serve a instalações de teste. Preserve o arquivo `app/signing/preview.p12` para atualizar previas existentes. O workflow verifica a assinatura e a impressão digital desse certificado. Um release oficial requer os secrets `MUX_RELEASE_KEYSTORE_BASE64`, `MUX_RELEASE_STORE_PASSWORD`, `MUX_RELEASE_KEY_ALIAS` e `MUX_RELEASE_KEY_PASSWORD`. Use a mesma chave em todos os releases e mantenha o `versionCode` crescente. A v1.2.0 usa 10403 para atualizar a v1.1.0 (10402). O workflow verifica o certificado e gera o SHA-256 do APK.

Para atualizar uma instalação já existente sem perder os links, o APK precisa ter o mesmo ID de pacote e a mesma assinatura da instalação anterior. Builds antigos feitos com a chave de debug temporária do GitHub só aceitam atualização por cima se essa chave original estiver disponível. O preview tem ID diferente e pode coexistir, mas começa com sua própria configuração.

O workflow baixa os pacotes do Termux Main com verificação do índice APT e empacota as dependências ELF. Os avisos encontrados nos pacotes são incluídos no APK. Para build local no Linux, use JDK 17, SDK 34, Gradle 8.7, APT, GnuPG, Python 3.10+, binutils e patchelf. Rode `bash scripts/fetch-runtime.sh arm64-v8a` e `gradle :app:assembleDebug -PmuxAbi=arm64-v8a`. Para universal, passe `universal` ao script e `-PmuxAbi=universal` ao Gradle.

## Reprodução

O serviço segura um wake lock parcial e pede prioridade para Wi-Fi enquanto o motor está ativo. O efeito do Wi-Fi lock depende da API, do dispositivo e do estado da tela. Em 4K, o HLS procura disponibilizar três segmentos iniciais e libera com dois se o terceiro atrasar. O alvo continua em 3 s por segmento e a duração efetiva depende dos quadros-chave.

Abra o painel interno para cadastrar as fontes e copie o manifesto local ou de rede para o Nuvio. Use **Desligar Servidor** no app ou na notificação (**Parar Servidor**) para encerrar o motor.

