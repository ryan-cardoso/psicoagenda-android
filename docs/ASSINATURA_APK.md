# Identidade permanente do PsicoAgenda

O APK de distribuição foi assinado fora do GitHub, e sua assinatura foi verificada. A chave privada não pertence ao repositório, a logs ou a artefatos do CI. Sua reserva privada foi preservada para o proprietário.

- Application ID: `br.com.psicoagenda.app`.
- Keystore: PKCS12, alias `psicoagenda-release`.
- Certificado público: [ASSINATURA_PUBLICA.pem](ASSINATURA_PUBLICA.pem).
- SHA-256 do certificado: `2FA34431BF546D889D7E10DDEC709523A1E8932DAE0F99302AA0F2FFBD8835C7`.
- A reserva privada chama-se `PsicoAgenda_RESERVA_PRIVADA_DA_ASSINATURA.zip`. Ela contém a chave cifrada, sua senha e orientações de custódia. Não enviar junto com o aplicativo.

## Atualizações

Usar SEMPRE a chave existente e um versionCode maior. Não gerar outra assinatura para uma atualização. O script `scripts/assinar-apk-local.sh` confere SHA de origem e hashes do artefato, verifica alinhamento de 16 KB, assina e valida o APK. A senha é lida de arquivo privado e não aparece em argumentos em texto claro.

A versão antiga debug usa outra assinatura: não será possível simplesmente substituí-la pela de distribuição. Se houver qualquer dado a preservar, exportar e conferir um backup `.psa` antes de substituir a instalação. Não desinstalar a versão anterior para resolver incompatibilidade sem possuir esse backup.

## Recuperação e reversão

Guardar reserva da assinatura e backups `.psa` em locais privados, separados do aparelho. A reserva da assinatura não recupera prontuários; apenas o backup `.psa` e sua senha fazem isso. Antes de atualizar, exportar e conferir backup de pacientes. Se uma atualização falhar, preservar o aparelho e os backups e solicitar correção; não instalar uma versão antiga sobre um banco mais novo nem apagar dados para forçar a atualização.

O fluxo manual `compilar-apk-final.yml` continua disponível como alternativa se o proprietário configurar seus segredos. Não é necessário configurá-los para receber o APK assinado produzido nesta revisão.
