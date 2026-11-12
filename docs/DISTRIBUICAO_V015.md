# PsicoAgenda 0.15 RC1 — APK assinado entregue

Revisão Android validada: `bf5648ccf6f537093ef01f6414c81ffa26905ed5`.

**APK de distribuição gerado e assinado com identidade permanente. A conferência nos aparelhos físicos ainda está pendente. Não registrar dados reais antes dessa conferência.**

## O que foi concluído

- Compilação de debug e release, testes JVM de ambos e lint Android aprovados.
- Novo teste de jornada pela interface real: criar cofre, cadastrar paciente, navegar pela agenda mensal/semanal e pelos quatro períodos financeiros, recriar a tela, autenticar novamente, preservar os registros e gravar um novo cadastro; repetir também após bloqueio manual.
- Corrigida a sessão de banco após bloqueio/recriação: os ViewModels da sessão são encerrados explicitamente antes de fechar o banco. Apenas recriar Activity mantinha os repositórios antigos vivos e podia deixar a interface vinculada a um banco já fechado.
- Android Test Orchestrator oferece instalação isolada por teste, sem compartilhar dados entre os cenários.
- Jornada de interface repetida em layout de tablet (1600×2560, densidade 240, largura de 1066 dp), além do layout compacto de celular.
- 8 testes instrumentados no layout de celular e 1 repetição da jornada no tablet: **9 execuções, 0 falhas, 0 ignorados**.
- Reserva privada da chave permanente preservada e verificada, incluindo recuperação do keystore e comparação com o certificado público. A chave privada e sua senha não foram enviadas ao GitHub.
- APK release assinado fora do GitHub e conferido pelas ferramentas oficiais do Android. Validação de certificado, assinatura v2/v3, permissões efetivas, flags de produção e alinhamento de 16 KB concluída.
- Utilitário local de assinatura validado ao assinar o próprio APK. Para PKCS12 com senha igual de chave/keystore, é fornecida somente a senha do keystore: a ferramenta a reutiliza sem consumir duas linhas do mesmo arquivo.

O commit posterior deste relatório/documentação e do pequeno ajuste do utilitário de assinatura não altera o código Android acima. O utilitário foi validado pela assinatura e verificação reais deste APK; a suíte Android não precisa ser repetida para essa alteração externa ao aplicativo.

## Evidências

- Compilação, testes JVM, lint debug/release e pacote de distribuição: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43223979087
- Integração real Room/SQLCipher e interface em dois layouts emulados: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43223979359
- Metadados conferidos no arquivo entregue: [APK_V015_VERIFICADO.json](APK_V015_VERIFICADO.json).
- Identidade de atualização e recuperação: [ASSINATURA_APK.md](ASSINATURA_APK.md).

## Arquivo entregue

- Nome: `PsicoAgenda_v0.15_ASSINADO.apk`.
- Tamanho: 22.132.291 bytes (aproximadamente 22 MB).
- Versão: `0.15.0-rc1`, versionCode 11, application ID `br.com.psicoagenda.app`.
- SHA-256 do APK: `bc6c88256525c0bdcd3baac3e16d1c0e028e6be7988be9714679fedc491727e1`.
- SHA-256 do certificado: `2FA34431BF546D889D7E10DDEC709523A1E8932DAE0F99302AA0F2FFBD8835C7`.
- Distribuição sem depuração, sem permissão INTERNET, backup automático do Android desativado e HTTP claro desativado.
- Quatro bibliotecas nativas de 64 bits inspecionadas, com segmentos ELF e empacotamento alinhados para páginas de 16 KB.

O guia `PsicoAgenda_COMECE_AQUI.txt` acompanha a entrega. O arquivo `PsicoAgenda_RESERVA_PRIVADA_DA_ASSINATURA.zip` é reservado ao proprietário; não deve acompanhar o APK enviado à usuária.

## O que ainda requer os aparelhos reais

Não foram acessados o tablet e o celular da usuária. Os testes emulados não comprovam rádio Bluetooth/Wi-Fi, sensores biométricos, políticas de bateria ou entrega de notificações desses aparelhos.

Antes de dados reais, confirmar com um paciente fictício: bloqueio/desbloqueio; exportação/importação de .psa no segundo aparelho; pareamento por código e transferência nos dois sentidos; aviso com app em segundo plano e após reinício; biometria se for utilizada; leitura e uso das telas. A conferência é descrita em linguagem simples no guia e não exige Android Studio nem programação.

A assinatura foi concluída. Os itens físicos de [CRITERIOS_LIBERACAO_CLINICA.md](CRITERIOS_LIBERACAO_CLINICA.md) permanecem em aberto até existir resultado real. O APK é uma versão candidata de distribuição, sem alegação automática de liberação clínica ou conformidade profissional.
