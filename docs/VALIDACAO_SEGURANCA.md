# PsicoAgenda — Validação técnica de segurança

Este relatório registra verificações reais executadas com **dados exclusivamente fictícios**.
Ele não é uma certificação de segurança ou uma autorização para uso com prontuários reais.

## Resultados verificados

- **Compilação Android e testes unitários:** sucesso, incluindo verificação das permissões do APK.
  Execução: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43136693360
- **Testes instrumentados em emulador Android 35:** sucesso, 2 testes executados, zero falhas, zero ignorados.
  Execução: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43136694276

### O que o emulador testou

1. `encryptedRoomDatabaseSurvivesLockAndReopen`: persistência em banco SQLCipher, checagem do cabeçalho cifrado e ausência de nome fictício em claro, bloqueio e reabertura, rejeição de senha incorreta, backup portátil AES-GCM, detecção de adulteração e restauração de dados fictícios. Inclui teste da proteção dos backups locais por cofre + Android Keystore; acesso bloqueado quando a sessão está fechada; plano discreto de lembretes acessível via Keystore após bloquear o cofre.
2. `screenIsProtectedAgainstScreenshots`: verifica que a tela Android utiliza `FLAG_SECURE`.

### Proteções e separação de responsabilidades

- O tempo de bloqueio após ficar em segundo plano usa `SystemClock.elapsedRealtime`, que não depende da hora ajustada manualmente. A lógica possui testes unitários para o limite de cinco minutos.
- Backups locais novos (`PSL2`) e imagens pessoais exigem cofre desbloqueado **e** proteção Android Keystore.
- Arquivos antigos de backup local podem ser lidos somente após desbloquear o cofre.
- O plano de notificações é uma exceção controlada: para reagendar alarmes após reiniciar o aparelho, é cifrado separadamente com o Android Keystore, sem nomes de pacientes ou prontuários.
- O APK não solicita a permissão INTERNET; Android Backup está desativado.
- Os testes e o APK executados são de **desenvolvimento**.

## Ainda pendente — NÃO utilizar prontuários reais

- Verificar **biometria forte** em aparelho físico: cadastro, autenticação com `CryptoObject`, cancelamento, falha, revogação e recuperação por senha.
- Testar bloqueio após cinco minutos em segundo plano e retorno no tablet/celular reais.
- Testar restauração portátil completa num segundo Android e as consequências de perder o aparelho ou a chave de backup.
- Validar sincronização Nearby entre dois Androids, inclusive falhas de conexão e conflitos simultâneos.
- Validar notificações após reiniciar o aparelho real, com o cofre bloqueado.
- Revisão adicional de segurança e privacidade de dados de saúde, retenção e documentos; preparação de APK de distribuição assinado, não depurável.
- Testes de uso cotidiano e de restauração antes de qualquer cadastro real.

**Decisão atual: proteção criptográfica funcional no emulador — APROVADA para testes fictícios. Uso clínico real — NÃO LIBERADO.**

## Revisão adicional — restauração portátil entre chaves independentes

- **Compilação Android e teste unitário:** sucesso. https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43190297857
- **Teste instrumentado Android 35:** sucesso; **3 testes executados, 0 falhas, 0 ignorados**. https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43190351097
- O teste `portableBackupRestoresUnderDifferentSqlCipherKey` criou dois bancos SQLCipher isolados, cada um com chave aleatória distinta, exportou backup portátil do primeiro e restaurou o conteúdo no segundo. Confirmou que a senha errada não modificou o destino e que os dados permaneceram cifrados após fechar e reabrir o banco de destino.
- Adicionada orientação na tela Configurações para guardar a senha de backup separadamente e confirmar a restauração antes de apagar o aparelho antigo.
- **Limitação:** dois bancos independentes no mesmo emulador não equivalem à transferência Nearby nem à recuperação em aparelhos Android físicos. Essas validações continuam pendentes.
