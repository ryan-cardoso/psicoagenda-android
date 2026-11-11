> **Situação em 11/11/2026:** versão 0.13 de desenvolvimento. Ainda NÃO compilada no Android. Não usar dados clínicos reais.

# PsicoAgenda v0.12 — fonte Android em revisão

**NÃO É APK.** Não inserir dados reais de pacientes. Não é preciso instalar nem configurar nada agora.

Esta revisão acrescenta conferência integral do backup automático após gravação em disco,
recuperação do estado do cofre na primeira abertura e testes de integridade e restauração.
O GitHub Actions de testes também está preparado para iniciar após envio à branch main.

**Leia primeiro:** `LEIA_PRIMEIRO_V012.txt` e `docs/RELATORIO_V012.md`.

---

# PsicoAgenda Android v0.11 — código-fonte, não APK

**Não usar dados reais de pacientes.** Esta versão reforça a restauração de cópias locais e a validação automatizada antes de permitir uma assinatura de release.

As cópias locais são verificadas da mais recente à mais antiga. Se a última estiver corrompida, pode-se recuperar uma cópia anterior válida; a tela informa essa circunstância. Nenhum dado é alterado até existir uma cópia validada e a usuária confirmar a substituição.

O GitHub Actions de release passou a exigir testes unitários e execução do teste de SQLCipher em emulador antes da assinatura. **Ainda não houve execução do workflow nem compilação de APK.**

Leia `LEIA_PRIMEIRO_V011.txt` e `docs/RELATORIO_V011.md`.

---
# PsicoAgenda Android v0.10 — preparacao para validacao

**Projeto fonte, NAO um APK pronto.** Nao inserir dados reais de pacientes. O usuario ainda nao precisa fazer nada nem instalar ferramentas.

Mudancas: imagens cifradas so abrem apos desbloqueio; fotos sao removidas da interface ao bloquear; remarcacoes respeitam expediente; projeto inclui teste instrumental de SQLCipher/Room em emulador e workflow GitHub manual para executa-lo. Os novos 13 testes estaticos passaram. **A compilacao Android ainda nao foi executada.**

Veja `LEIA_PRIMEIRO_V010.txt` e `docs/RELATORIO_V010.md` para situacao, resultados e dependencias restantes.

---

# PsicoAgenda Android — Versão 0.9 (código-fonte de desenvolvimento)

> **Importante:** esta versão não é um APK compilado. Não utilize com dados reais de pacientes. O usuário não precisa instalar nem configurar nada agora. Consulte `AVANCO_V09_LEIA_PRIMEIRO.txt` e `docs/RELATORIO_ETAPA_V09.md` para as alterações e as 101 verificações locais concluídas.

**Novidades v0.9:** alarmes com horários armazenados criptografados, códigos sem colisão, limites para descompactação, validação dos backups internos antes da substituição e verificação futura da permissão de Internet do APK no GitHub Actions.

---

# PsicoAgenda Android — v0.8 (revisão de sincronização e lembretes)

**Atenção:** este é o projeto-fonte atualizado, não um APK validado e não uma versão autorizada para pacientes reais. Não é preciso instalar nada até a entrega final.

**Novidades:** linhas-base de sincronização preservadas e verificadas por conteúdo SHA-256; migração Room 1→2 sem apagar prontuários; cálculo de lembretes após mudança de fuso; aviso para ativar Wi-Fi e Bluetooth antes do Nearby.

Leia `docs/RELATORIO_ETAPA_V08.md` e `AVANCO_V08_LEIA_PRIMEIRO.txt`. Os testes locais passaram, mas a compilação Gradle e o uso em Android continuam sem validação.

---

# PsicoAgenda Android — v0.7 (revisão de segurança e recuperação)

**Data da revisão:** 11 de novembro de 2026. **Estado:** projeto-fonte de desenvolvimento; não é APK e NÃO está liberado para pacientes reais.

## Mudanças reais desta rodada, em relação ao ZIP v0.6

1. Desbloqueio por **biometria forte opcional**, protegido por chave exclusiva do Android Keystore que exige autenticação a cada uso. A biometria só pode ser ativada após o desbloqueio com a senha; senha original continua sendo alternativa. Chave biométrica invalidada não causa perda do banco: use a senha.
2. Reestruturação do backup `.psa` v3: derivação PBKDF2-HMAC-SHA256 com 600.000 iterações, AES-256-GCM com cabeçalho autenticado; mesma estrutura portátil da versão v0.6. Limites explícitos de tamanho e limpeza de arrays de senhas/chaves temporárias.
3. **Validação do calendário durante restauração/sincronização:** duas consultas ativas, consultas em período bloqueado, bloqueios coincidentes e horário atravessando a meia-noite passam a ser recusados. Não é permitido 'mesclar e deixar o conflito'. As sessões canceladas/remarcadas permanecem no histórico e não ocupam vaga.
4. Backup automático passa a ser verificado **ao abrir e desbloquear o app**, mesmo que não haja edição de dados. Continuação do backup após alterações permanece. Cópia automática interna continua vinculada ao aparelho, não substituindo exportação manual.
5. Alterar a antecedência do lembrete nas configurações passa a reagendar imediatamente alarmes locais e entradas de reinicialização, em vez de esperar uma nova edição de consulta.
6. Testes JUnit de criptografia adicionados à suíte do futuro Gradle; harness JVM executado localmente.

## Validação desta rodada

- 10 verificações de regras de agenda e centavos — passaram.
- 14 cenários de lógica de mesclagem simulada — passaram.
- 24 cenários do validador de backup **extraído do código real** — passaram.
- 13 testes JVM reais do mecanismo criptográfico portátil — passaram.
- Conferências estáticas: XML, YAML, permissões e ligações das telas — passaram.

**NÃO VALIDADO:** compilação Gradle/Android, interação real do BiometricPrompt, SQLCipher no Android, notificação com o app fechado, pareamento entre dispositivos, restauração em aparelho novo e usabilidade. Não é possível atestar um APK ou segurança clínica com esses testes. Consulte `docs/RELATORIO_VALIDACAO_V07.md`.

**Não precisa instalar nada agora.** A configuração do GitHub Actions e geração do APK ficam para a etapa final, após validação.

---

## Documentação da fundação e versões anteriores

# PsicoAgenda — projeto Android integrado v0.6 (revisão de segurança e integridade)

**Aplicativo pessoal, offline e sem servidor de prontuários para uma profissional de psicologia.**
Uma interface Kotlin + Jetpack Compose para **tablet Android (prioridade)** e **celular Android**, com banco local SQLCipher/Room e sincronização de proximidade via Nearby Connections.

> **IMPORTANTE: NÃO ESTÁ LIBERADO PARA DADOS REAIS.** O código-fonte foi produzido e partes testadas em um ambiente sem Android SDK, sem Gradle e sem dispositivos Android. Não houve compilação final do APK, teste de instalação, teste com banco SQLCipher real, teste de backup/restauração físico ou teste Nearby em dois aparelhos. A implementação no código não é evidência de funcionamento em produção. Testes finais de segurança, LGPD e recuperação continuam obrigatórios.

## Revisão v0.6 — mudanças desta rodada (11/11/2026)

**Esta é uma evolução do código-fonte integrado, não um APK testado.** O usuário não precisa instalar nada agora; a instalação e o GitHub Actions ficam para a etapa final combinada.

- **Sincronização transacional:** recebimento é reavaliado DENTRO da transação Room; leitura atual, decisões, substituição, auditoria e atualização da linha-base acontecem juntos. Isso reduz a chance de perder edições feitas enquanto a usuária revisava conflitos. A operação inteira é revertida se falhar.
- **Históricos protegidos:** pagamentos, documentos, revisões de prontuários e auditoria com mesmo ID e conteúdos diferentes bloqueiam a sincronização, mesmo se alguém tentar selecionar “usar recebido”. É necessária análise antes de prosseguir; não há substituição automática.
- **Backup mais restritivo:** conferência de identificadores duplicados, referências a pacientes/consultas, valores pagos acima do valor contratado, datas e horários, status, documentos e históricos antes de modificar o banco.
- **Regras de atendimento:** sessões encerradas não podem ser remarcadas como se fossem futuras; cancelamento com pagamento exige revisão; sessões já remarcadas não recebem novos pagamentos.
- **Cofre:** a entrada nas telas agora aguarda o banco SQLCipher abrir fisicamente, além da conferência da senha.
- **Agenda do dia:** resumo de próximos atendimentos aparece após desbloqueio, somente uma vez ao dia, com atalho para a agenda. Uma implementação duplicada foi removida.
- **Privacidade:** alerta explícito de que PDF e CSV exportados não são criptografados. Falha de cópia automática não é escondida após uma gravação bem-sucedida.

### Testes EXECUTADOS nesta revisão

Foi executado no ambiente local, usando o compilador Kotlin disponível e simuladores mínimos das entidades (sem Android SDK):

- **10 verificações** de agenda/valores com `scripts/ValidarRegras.kt`.
- **14 cenários** do algoritmo de `SyncMergeEngine.kt` contra objetos simulados.
- **18 cenários** da função *real* `BackupManager.validate()` extraída automaticamente do código, com entidades simuladas.

Também foram adicionados testes JUnit ao projeto Android para o Gradle executar quando puder compilar. **Eles ainda não foram executados no Android/Gradle.** Nenhum dos testes locais exercita Keystore, SQLCipher, permissões Nearby, backup físico, notificações do sistema ou interface Compose. A compilação Android e a geração do APK continuam PENDENTES.

## O que contém esta entrega

### Agenda e pacientes
- Cadastro administrativo com nome, contatos, nascimento, responsável, valores, modalidade, observações **administrativas** e cor própria; arquivamento sem apagar históricos.
- Agenda em **dia, semana e mês**, histórico de meses anteriores, horários bloqueados, bloqueio por período e detecção de sobreposição.
- Sessões individuais e séries semanais ou quinzenais com **+5 / +10 / +15 consultas**, checagem de conflito por data.
- Edição de uma consulta ou das próximas consultas futuras da série, sem sobrescrever sessões encerradas; transações atômicas.
- Situações: agendado, confirmado, pendente, realizado, falta, cancelado e aguardando remarcação; remarcação preserva o original e oferece horários livres sugeridos.
- Lista de espera com preferências de dia/período e propostas de horários vagos.

### Prontuários, documentos e financeiro
- Evoluções clínicas em tabela **separada** da agenda, com versões antigas preservadas.
- Documentos PDF/imagem/texto associados ao paciente em banco cifrado, com limite de 5 MB por arquivo e exportação manual.
- Pagamento parcial por consulta, método, data real de recebimento, taxa individual, cobrança de faltas escolhida individualmente.
- Painel de hoje, financeiro mensal, **resumo anual** e relatórios mensais PDF/CSV; fechamento mensal original imutável.
- Trilha de auditoria para gravações relevantes.

### Segurança, backups e dois Androids
- Banco local com Room 2.8.5 e **SQLCipher 4.19.1**, chave aleatória de 256 bits protegida por senha PBKDF2 600 mil iterações **mais Android Keystore**.
- Proteção por senha (mínimo 10 caracteres), bloqueio manual/por inatividade e proteção de capturas de tela (`FLAG_SECURE`). **Biometria e PIN separado ainda não foram implementados.**
- Backup portátil `.psa` AES-256-GCM com senha própria, validação antes da restauração, confirmação antes de substituir o banco.
- Backups automáticos criptografados **locais ao aparelho**, criados apenas enquanto o app está aberto/desbloqueado, mantendo as últimas cinco cópias. Não substituem um backup externo; não sobrevivem à perda/desinstalação.
- Transferência local usando Nearby Connections, confirmação do mesmo código de pareamento, arquivo temporário criptografado, mesclagem conservadora e escolha **explícita por registro** quando houver conflito. O funcionamento real requer teste em dois Androids próximos; não funciona à distância sem um intermediário.
- Lembretes locais discretos, mesmo com aplicativo fechado quando o Android permitir a entrega do alarme. **Não há garantia de minuto exato**; não contêm nome de paciente na notificação.
- Sem permissão `INTERNET` **no manifesto de origem** e sem backend de prontuários; permissões efetivas do APK ainda dependem de conferir o manifesto mesclado depois de compilar.
- Temas claro/escuro, cor principal, cores de pacientes, ajuste de letras, fundo e imagem de perfil (imagens cifradas, locais).

## Situação de validação

| Verificação | Situação |
|---|---|
| Código das regras de datas e dinheiro compilado/executado com Kotlin | 10 verificações passaram nesta rodada |
| Núcleo de operações compilado com banco/DAO simulados | 23 cenários registrados na revisão anterior; não repetidos nesta rodada |
| Conciliação de versões entre dois bancos simulados | 14 cenários de lógica executados nesta rodada; o histórico anterior registrava 5 |
| Validação da estrutura do backup | 18 cenários da função de validação executados nesta rodada |
| Arquivos Kotlin/Compose e integração completos | NÃO compilados nesta rodada (Android SDK indisponível) |
| Compilação Android pelo Gradle/Android SDK | **NÃO EXECUTADA** |
| Aplicativo iniciado no Android real/emulador | **NÃO EXECUTADO** |
| Banco SQLCipher / Keystore / backup e recuperação em aparelho | **NÃO TESTADO** |
| Sincronização Nearby em dois aparelhos | **NÃO TESTADA** |
| Auditoria de segurança, confiabilidade e adequação profissional | **PENDENTE** |
| APK assinado de distribuição | **NÃO PRODUZIDO** |

### Por que não há APK aqui?
Este ambiente não dispõe do Android SDK, Gradle e dependências Maven/Google acessíveis para compilar o projeto. **Não é correto chamar o código de APK pronto.** O repositório inclui dois fluxos GitHub Actions para gerar APK de depuração e, após validação e configuração segura da assinatura, um APK assinado. As instruções para o proprietário executar o GitHub Actions serão apresentadas somente ao final do desenvolvimento/validação, conforme combinado.

## Estrutura do projeto

```text
.github/workflows/
  compilar-apk-teste.yml         compilação de testes sob comando manual
  compilar-apk-final.yml         compilação de versão assinada, após validação
app/src/main/java/br/com/psicoagenda/
  MainActivity.kt                controle de sessão/bloqueio e entrada
  data/                          Room/SQLCipher, dados e regras transacionais
  security/                      cofre local e Android Keystore
  backup/                        backup portátil e cópias automáticas
  sync/                          Nearby e resolução de conflitos
  notify/                        alarmes e notificações discretas
  export/                        CSV/PDF
  domain/                        horários, conflitos e valores em centavos
  ui/                            telas Compose para tablet e celular
app/src/test/                     testes unitários de regras e conciliação
referencia-html/                  protótipo HTML antigo como referência visual
scripts/                          validação Kotlin de regras puras
```

## Pontos para a validação antes de uso real
1. Corrigir qualquer erro de compilação que o GitHub Actions relatar — não houve execução Android aqui.
2. Executar testes de interface no tablet e celular, inclusive telas pequenas, orientação horizontal, acessibilidade e notificações.
3. Testar *sem perda* cofre, desbloqueio, lock/unlock, backup externo, restauração com senha correta/incorreta e documentos grandes.
4. Testar no Nearby descoberta, permissões Android 8–16, desconexões no meio de transferência, conflitos de alterações simultâneas e mescla nos dois sentidos.
5. Testar restauração sem dados reais, reinstalação, desinstalação, perda de aparelho e revogação de acesso. Não presumir que o backup local recupera dados após a perda.
6. Revisar privacidade, segurança e retenção do prontuário conforme deveres profissionais e legislação aplicável, sem alegar conformidade automaticamente.
7. Antes de chamar de versão final, definir estratégia de assinatura permanente, política de atualização e, caso desejado, adicionar biometria/PIN separado.

## Decisões definitivas desta versão
- Aplicação local de **uma única profissional**, sem servidor de armazenamento e sem conta multiusuário.
- Dados de pacientes nunca são carregados no GitHub Actions: o repositório contém somente **código-fonte e dados fictícios**. O app não envia prontuários à nuvem.
- Sem internet obrigatória para funcionar; sincronização exige aparelhos próximos e abertos.
- O HTML anterior é apenas **referência**; não foi migrado para produção (continham apenas dados de teste).
- Não usar o aplicativo com pacientes reais antes de terminar as validações descritas.

## Referências técnicas
- Android/Compose: https://developer.android.com/jetpack/compose
- Room: https://developer.android.com/jetpack/androidx/releases/room
- SQLCipher Android: https://github.com/sqlcipher/sqlcipher-android
- Nearby Connections: https://developers.google.com/nearby/connections/overview
- GitHub Actions: https://docs.github.com/actions
