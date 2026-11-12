# Revisão de conclusão funcional — 12/11/2026

Repositório privado: https://github.com/praimoshutsik/psicoagenda-android

## Alterações

- Agenda semanal agora lista os sete dias, em ordem cronológica, incluindo bloqueios; cada consulta mostra sua data. Calendário mensal continua selecionando o dia.
- Financeiro agora permite dia, semana, mês e ano, com navegação por período. Recebimentos seguem a data real de pagamento; a receber representa o saldo de agendadas/confirmadas/pendentes, realizadas e faltas cobradas; pendência já devida aparece separadamente. Canceladas, remarcadas, aguardando nova data e faltas sem cobrança não inflam a previsão.
- Pacientes arquivados podem ser consultados em filtro próprio, mantendo o histórico; prontuários e documentos também permanecem acessíveis nos seletores, identificados como arquivados.
- Sugestões usam minutos inteiros, sem virar o relógio após meia-noite. Na remarcação respeitam o expediente configurado e filtram horários passados antes de limitar as sugestões.
- Prévia da sincronização é recalculada após cada escolha de conflito e somente permite aplicar um resultado válido. A revalidação transacional final permanece.
- Personalização permite rolagem em telas menores; seletores financeiros também permitem rolagem horizontal.
- Corrigido recurso de tema incompatível com Android 8.0; a opção de navegação clara fica restrita a Android 8.1 ou posterior.
- Versão 0.14.0-validacao, código 10. Workflow de compilação passa a exigir lint. Alterações em qualquer área do app acionam testes instrumentados.
- Fluxo manual de APK assinado preparado sem configurar segredos, executar assinatura, publicar release ou instalar.

## Testes desta revisão

Código Android validado: `e9f8d625f12625802e44d647c603f7220fa992e5`. A atualização posterior desta documentação não altera o aplicativo.

| Verificação | Resultado confirmado |
|---|---|
| Compilação Android e APK debug | Aprovados; artefato `PsicoAgenda-APK-TESTES` gerado |
| Testes JVM, incluindo financeiro e escolhas de sincronização | Aprovados pelo Gradle |
| Lint Android | Aprovado sem erros; permanecem avisos de manutenção (versões mais novas, sugestões KTX e compatibilidade de atributos), sem desativar a checagem |
| Inspeção do APK efetivo | Sem INTERNET, backup Android desativado, tráfego HTTP claro desativado |
| Testes Python do verificador de permissões | 9 aprovados, também executados localmente |
| Emulador Android 35 / SQLCipher real | 7 executados, 0 falhas, 0 ignorados |
| XML de recursos e YAML dos três workflows | Válidos |
| Novo fluxo de assinatura release | YAML verificado; execução e assinatura ainda não realizadas |

Compilação/lint/artefato: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43208342475

Testes instrumentados: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43208342299

Os sete cenários executados foram:

1. `agendaRecurrenceRescheduleAndPaymentsPreserveHistory`: recorrência com data bloqueada, conflito sem escrita parcial, remarcação pendente e concluída, pagamento parcial/valor excessivo, arquivamento preservando consultas, pagamento, evolução e documento.
2. `encryptedRoomDatabaseSurvivesLockAndReopen`: banco SQLCipher, bloqueio/reabertura e recuperação pela senha após configuração biométrica inválida.
3. `notificationContainsNoPatientIdentifiersAndIsSecretOnLockscreen`: aviso sem identificação clínica e oculto na tela bloqueada.
4. `portableBackupRestoresUnderDifferentSqlCipherKey`: recuperação portátil com chave independente.
5. `encryptedRemindersRearmWithVaultLocked`: plano de lembretes cifrado, adulteração e reagendamento com cofre bloqueado.
6. `screenIsProtectedAgainstScreenshots`: proteção de captura da tela.
7. `conflictingRemoteAppointmentsNeverPartiallyModifyDatabase`: mesclagem recusada sem alteração parcial de dados e linha-base.

**Gerar APK debug não tem bloqueio de compilação nesta revisão: ele já foi gerado.** APK final assinado depende de confirmar/configurar a chave permanente e executar o fluxo manual de release. Nenhuma credencial ou configuração de conta foi alterada. A liberação de uso real continua condicionada às verificações físicas abaixo.

## Limites que não podem ser encerrados apenas no GitHub

- Conexão Nearby física tablet↔celular, permissões, interrupção e reconexão, transferência nos dois sentidos.
- Biometria forte física, cadastro/remoção de digitais e recuperação pela senha.
- Entrega de notificação pelo Android real, incluindo reinício, economia de bateria e app fechado. Alarmes são inexatos e planejam até 80 compromissos dentro de 60 dias; abrir o app recalcula o plano.
- Usabilidade física em tablet/celular, orientação e letras ampliadas. Não foi executado teste automatizado de interação Compose nesta revisão.
- Assinatura permanente: código suporta assinatura e há workflow manual, mas esta revisão não inspeciona/configura segredos nem atesta a existência de uma chave permanente. O novo workflow de release não foi executado.

Não há necessidade de instalar Android Studio pelo usuário. Testes físicos e assinatura de distribuição devem acontecer somente na etapa final, após a revisão de código. Um APK debug gerado pelo CI não comprova por si só prontidão para uso clínico.
