# PsicoAgenda — Segurança da sincronização direta

O projeto funciona sem servidor externo e não usa dados reais durante os testes.

## Melhorias implementadas nesta revisão

- Sessões Nearby possuem identificador de geração e endpoint autenticado. Uma desconexão ou novo pareamento invalida trabalhos assíncronos de uma sessão anterior.
- Uma prévia recebida é descartada quando a conexão autenticada termina; não pode ser aplicada depois de reconectar.
- Somente o aparelho autenticado pode enviar metadados e arquivos aceitos pelo controlador de sincronização.
- Cabeçalhos de transferência possuem tamanho máximo, formato validado, SHA-256 e chave de 32 bytes.
- Cabeçalhos duplicados e mais de duas transferências pendentes são recusados.
- Os buffers temporários de transferência e as chaves efêmeras são apagados após o processamento, inclusive em falhas conhecidas.
- Arquivos novos não substituem silenciosamente uma prévia já recebida e ainda não confirmada.
- A tela de prévia bloqueia a mesclagem quando dois agendamentos de IDs diferentes ocupariam o mesmo horário.
- A restauração/mesclagem permanece transacional no Room/SQLCipher, de modo que validação recusada não deve aplicar uma atualização parcial.

## Testes adicionados

- Testes JVM para endpoint não autenticado, reconexão ao mesmo endpoint, trabalho assíncrono de geração anterior, metadados falsos e tamanho/forma de identificadores.
- Teste JVM de colisão entre dois agendamentos independentes com IDs distintos.
- Teste instrumentado Android `conflictingRemoteAppointmentsNeverPartiallyModifyDatabase`: conflito entre agendas com chaves locais protegidas, recusa da mesclagem e comparação do banco antes/depois.

## Evidências

- Compilação Android e testes JVM: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43195528791
- Teste instrumentado Android com rollback de mesclagem: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43195577340

**Resultado confirmado:** execução do emulador Android 35 concluída com sucesso, 4 testes instrumentados executados, 0 falhas e 0 ignorados. Inclui `conflictingRemoteAppointmentsNeverPartiallyModifyDatabase`, que verificou rollback e ausência de mudanças de agenda/auditoria/linha-base quando uma mesclagem deveria ser recusada. O teste da política de sessão Nearby foi executado como teste JVM no fluxo de compilação.

## Validações restantes e limites

- **Não foi testada uma conexão física** entre tablet e celular.
- Testar permissão de Wi-Fi/Bluetooth em Androids reais, pareamento manual por código, envio, recebimento e retorno.
- Testar perda de conectividade durante transferência FILE, cancelamento, reconexão e limpeza dos arquivos cifrados temporários.
- Testar mesclagem nos dois sentidos, conflitos simultâneos de cadastro, prontuário e agenda, e preservação de pagamentos/auditoria.
- Verificar que nenhuma informação clínica se torna visível no sistema enquanto o cofre estiver bloqueado.
- Os backups portáteis e a criptografia do banco passam por verificações separadas, mas não substituem teste de sincronização real.

**Ainda NÃO utilizar prontuários reais até a revisão de segurança e os testes físicos estarem completos.**
