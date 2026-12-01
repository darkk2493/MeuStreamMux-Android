# MeuStreamMux-Android · Etapa 2

App Kotlin para celular, Android TV e TV Box, com motor MeuStreamMux 1.4.0. SDK mínimo 26 e alvo 34. A configuração e o cache FFprobe ficam em armazenamento privado persistente. Os temporários HLS ficam em cacheDir e são limpos quando o motor encerra. A próxima inicialização também remove resíduos de sessões anteriores.

## Gerar o APK de teste no GitHub

1. Publique esta pasta como a raiz do repositório Android.
2. Abra **Actions → Build Android APK → Run workflow**. Use **arm64-v8a** como padrão ou selecione **universal** para incluir também **armeabi-v7a**, útil em aparelhos com sistema de 32 bits.
3. Baixe o artefato da execução concluída. O APK tem assinatura de depuração e destina-se a testes.

O workflow usa o repositório oficial Termux Main, verifica as assinaturas do índice APT e baixa os pacotes nodejs-lts, ffmpeg e suas dependências sem executar scripts de instalação. Empacota a cadeia de dependências ELF em jniLibs, reescreve nomes versionados para nomes extraíveis pelo Android e inclui os avisos de licença disponíveis nos pacotes. O arquivo packages.txt no APK registra as versões baixadas. Nenhuma variável de URL ou hash manual é necessária.

Para build local, no Linux, use JDK 17, SDK 34, Gradle 8.7, APT, GnuPG, Python 3.10+, binutils e patchelf. Rode `bash scripts/fetch-runtime.sh arm64-v8a` seguido de `gradle :app:assembleDebug`. Para o universal, passe `universal` ao script e `-PmuxAbi=universal` ao Gradle.

## Compatibilidade

Os executáveis oficiais do Termux podem ter caminhos compilados para o app Termux, além de dependências carregadas sob demanda. O empacotador resolve as dependências ELF declaradas e os caminhos de busca do linker. Isso não equivale a recompilar o runtime para o pacote MeuStreamMux. Se o motor esbarrar em um caminho interno fixo ou API incompatível, esse componente precisará de build próprio para Android/Bionic com prefixo adequado.

Valide o primeiro APK em um aparelho real antes de distribuir: ligue o servidor, confirme o manifesto e os binários no painel, teste reprodução 4K/HDR, áudio e HTTPS, pare o serviço e confirme que os temporários foram removidos. Confira as condições de redistribuição dos binários escolhidos antes de publicar fora do ambiente de teste.

## Uso

Ligue o serviço pelo app. Abra o painel interno para cadastrar as fontes e copie o manifesto local para o Nuvio no mesmo aparelho ou o link de rede para a TV. Use **Desligar Servidor** no app ou na notificação para encerrar o motor.
