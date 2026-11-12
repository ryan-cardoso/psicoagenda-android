# PsicoAgenda — Avisos discretos, reinicialização e biometria

**Status:** versão em desenvolvimento, sem autorização para dados reais de pacientes.

## Revisão automatizada

A rotina de lembretes agora possui teste instrumentado Android que:

1. Cria uma consulta **fictícia** futura e solicita agendamento ao AlarmManager.
2. Confirma que horários e identificadores não são armazenados em texto claro nas preferências.
3. Bloqueia a sessão SQLCipher e confirma que o plano discreto pode ser recuperado pelo Android Keystore.
4. Confirma o número de alarmes futuros reenviados ao AlarmManager e exercita os broadcasts `BOOT_COMPLETED` e `TIME_SET` com o cofre bloqueado.
5. Adultera o conteúdo cifrado e confirma que a reativação é recusada, sem abrir o banco.
6. Inspeciona a própria notificação Android e exige mensagem genérica e `VISIBILITY_SECRET` na tela bloqueada.

O teste de emulador inclui ainda SQLCipher, backups e rollback de sincronização; o fluxo só fica verde se **todos os testes exigidos forem realmente executados, sem falhas ou testes ignorados**.

Execuções:
- Compilação APK: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43198980358
- Testes Android: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43198980351

**Resultado real confirmado:** Android 35 emulado; 6 testes instrumentados executados, 0 falhas e 0 ignorados. O GitHub validou explicitamente os testes `encryptedRemindersRearmWithVaultLocked` e `notificationContainsNoPatientIdentifiersAndIsSecretOnLockscreen` junto com os quatro testes de segurança anteriores.

## O que este teste NÃO prova

- O broadcast foi **simulado no emulador**; ainda é preciso reiniciar um Android físico para garantir entrega após reinicialização real.
- O teste confirma envio do alarme para o `AlarmManager`, **não** a entrega exata da notificação no minuto previsto.
- Política de economia de bateria, autorização de notificação no Android 13+, mudanças de fuso horário, modo Não Perturbe e aparelhos de fabricantes diferentes ainda exigem validação física.
- Não testamos impressão digital verdadeira, invalidação de chave biométrica por recadastro, nem cancelamento real do prompt. A senha principal segue como recuperação, mas o fluxo deve ser experimentado no aparelho da usuária.
- A quantidade máxima de avisos planejados é de 80 dentro de 60 dias. Sessões adicionais permanecem no calendário, mas não são agendadas como alarmes nesta rodada.

## Antes do uso clínico

Testar com **nomes inventados**, primeiro em tablet e celular. Confirmar que o bloqueio por inatividade exige senha ou biometria; ativar/desativar a digital; reiniciar aparelho com cofre fechado; deixar passar o horário de alarme; negar permissão de notificação; alterar fuso; conferir se não aparecem informações clínicas. Só depois avaliar a liberação com backup portátil externo comprovadamente restaurável.

**Nenhum teste pode ser marcado como aprovado somente por ter sido compilado; confira resultado final do GitHub Actions.**
