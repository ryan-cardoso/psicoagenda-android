# PsicoAgenda — Critérios para liberar o uso profissional

**Status atual: EM TESTES. Não cadastrar pacientes nem informações clínicas reais.**

O aplicativo armazena dados de saúde sensíveis. Uma compilação verde ou criptografia funcional não garante, sozinha, privacidade e recuperação.

## Validações automatizadas

- [x] Banco SQLCipher testado em emulador Android com gravação, bloqueio e reabertura.
- [x] Rejeição de senha errada e de backup portátil adulterado.
- [x] Proteção de tela FLAG_SECURE verificada em emulador.
- [x] Cópia local requer cofre aberto e Android Keystore.
- [x] Bloqueio após cinco minutos utiliza contador monotônico (regras testadas).
- [x] Recuperação do backup .psa em **banco SQLCipher com outra chave** no emulador Android, sem aceitar senha incorreta nem alterar o banco antes da restauração. Execução: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43190351097
- [x] Tratamento de sessão antiga e metadados de transferência testado no JVM; rollback de conflito entre consultas confirmado em banco Room/SQLCipher de emulador Android, sem gravação parcial. Execução: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43195577340
- [x] Lembretes cifrados reagendados pelo AlarmManager com o cofre bloqueado; teste de adulteração de plano e aviso sem dados clínicos e oculto na tela de bloqueio. Execução Android: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43198980351
- [ ] Reinicialização física e entrega real da notificação no horário desejado, em tablet e celular.
- [x] Simulação de configuração biométrica inválida com desbloqueio posterior pela senha principal e bloqueio ao iniciar nova Activity, no Android emulado. Execução: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43202280759
- [ ] Testes completos de biometria forte em Android físico.

## Distribuição 0.15 RC1

- [x] APK release assinado com chave permanente preservada para o proprietário.
- [x] Assinaturas v2/v3, certificado público, manifesto efetivo e alinhamento de 16 KB conferidos no APK entregue.
- [x] Jornada real de interface em layouts emulados de celular/tablet: criação de cofre, navegação e novas gravações após recriação e bloqueio manual.
- [x] 9 execuções instrumentadas aprovadas, 0 falhas e 0 ignorados; testes JVM e lint debug/release aprovados.

Evidências e limites: [DISTRIBUICAO_V015.md](DISTRIBUICAO_V015.md). A assinatura e os testes emulados não encerram os itens físicos abaixo.

## Revisão funcional 0.14

- [x] Teste transacional de recorrência com conflito, remarcação, pagamento parcial e histórico de paciente arquivado, incluindo preservação de evolução e documento.
- [x] Compilação, testes JVM, lint sem erros e inspeção das permissões do APK debug.
- [x] Sete testes instrumentados aprovados, zero falhas e zero ignorados na revisão `e9f8d625f12625802e44d647c603f7220fa992e5`.

Evidências: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43208342475 e https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43208342299.

Esta evidência não conclui os testes físicos abaixo nem a assinatura permanente. O fluxo manual de release foi preparado, mas ainda não executado. Relatório: [REVISAO_V014.md](REVISAO_V014.md).

## Testes obrigatórios nos dois aparelhos Android (dados fictícios)

1. **Tablet principal**: instalar APK de distribuição assinado; criar senha; cadastrar pacientes fictícios, consultas, prontuário e pagamento.
2. **Bloqueio**: deixar em segundo plano por mais de cinco minutos, retornar, confirmar que exige senha/biometria; testar bloqueio manual e sistema bloqueado.
3. **Biometria**: ativar somente após autenticação por senha; cancelar prompt; falhar autenticação; cadastrar/remover impressão digital; confirmar recuperação por senha sem perder registros.
4. **Backup portátil**: exportar .psa com senha distinta da senha do aplicativo; verificar que o arquivo não revela dados; guardar também uma cópia fora do dispositivo.
5. **Celular secundário**: instalar o mesmo APK assinado, criar cofre independente, importar .psa usando a senha de backup e conferir todas as tabelas e anexos fictícios.
6. **Restauração errada**: tentar abrir arquivo adulterado e senha incorreta; o banco atual não pode mudar.
7. **Sincronização local**: parear por código, transferir alterações tablet↔celular, interromper Wi-Fi/Bluetooth, retornar, criar conflitos em ambos; nenhum registro clínico pode ser perdido silenciosamente.
8. **Notificações**: reiniciar aparelho com cofre bloqueado; conferir alarmes e ausência de nomes/detalhes de pacientes na tela bloqueada.
9. **Recuperação de falha**: simular perda do aparelho de teste apenas **depois** de possuir e conferir backup portátil; confirmar restauração completa.
10. **Distribuição**: APK release assinado com chave guardada pela usuária; backup, atualização e rollback documentados; ausência de log clínico e permissões excessivas.

## Limites conhecidos

- Sem servidor: aparelhos precisam estar próximos para sincronização direta. Fora do alcance não há sincronização contínua.
- Cópias automáticas locais são perdidas na desinstalação/perda do aparelho. Apenas arquivo .psa externo com sua senha permite recuperação em outro Android.
- Sem controle de acesso à senha/biometria da usuária, o próprio Android comprometido não oferece proteção absoluta.
- Uma boa política de retenção, documentação, consentimento e segurança operacional permanece necessária para dados clínicos e LGPD.
- Não marcar como concluído um teste sem relatório e verificação do resultado.

## Uso do GitHub

As compilações e testes ficam em **Actions**. Para uso clínico real, o resultado de todos os itens aplicáveis deve ser registrado com links para execução e evidências. Este documento é uma lista de verificação, não uma certificação jurídica ou de segurança.

