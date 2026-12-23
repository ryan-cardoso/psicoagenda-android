# PsicoAgenda Android — 0.15 RC1

Aplicativo local para uma profissional de psicologia, com interface para tablet e celular Android. Sem backend de prontuários e sem permissão INTERNET no manifesto do APK verificado pelo CI. O GitHub armazena somente código e dados fictícios de teste.

**APK de distribuição assinado gerado. Ainda não liberar dados clínicos reais antes da conferência física:** faltam confirmar proximidade, biometria e entrega de lembretes nos aparelhos da usuária. A assinatura permanente foi concluída; o guia simples acompanha o APK.

## Funcionalidades no código

| Área | Implementação |
|---|---|
| Agenda | Dia, semana completa e calendário mensal interativo; navegação por datas antigas; expediente e bloqueios |
| Conflitos | Sobreposição recusada em agendamento, edição, remarcação, restauração e mesclagem |
| Recorrências | Semanal/quinzenal, primeira consulta mais 5/10/15 próximas; datas conflitantes informadas; edição futura de série |
| Remarcação | Novo horário ou aguardando definição; vínculo entre original e substituta; sugestões conforme expediente |
| Lembretes | Antecedência configurável, avisos discretos, plano cifrado e reagendamento após reinício/fuso |
| Status e histórico | Agendado, confirmado, pendente, realizado, falta, cancelado, remarcado e aguardando remarcação; histórico por paciente, incluindo arquivados |
| Financeiro | Dia/semana/mês/ano, recebido por data de pagamento, saldo previsto e saldo já devido; pagamentos parciais; faltas cobradas somente por escolha explícita |
| Relatórios | PDF/CSV mensais, resumo anual e fechamento original preservado |
| Personalização | Cores por paciente, tema, cor principal, letras, perfil e fundo cifrados; preferências visuais locais ao aparelho |
| Criptografia | Room/SQLCipher, senha e Android Keystore; biometria forte opcional, bloqueio e proteção de captura |
| Backup | .psa portátil AES-GCM com senha própria; validação antes de restaurar; cinco cópias automáticas locais; fallback para cópia anterior válida |
| Sincronização | Nearby Connections, aparelhos próximos e desbloqueados, conferência de código, transferência cifrada, prévia e escolhas por registro; mesclagem transacional |

Sincronização é manual, em ambos os sentidos, entre aparelhos próximos. Não há sincronização remota contínua. Cópias automáticas são verificadas ao abrir/alterar dados, no máximo uma vez por 24 horas, e são perdidas na desinstalação; backup portátil externo continua necessário. Preferências e imagens de personalização não integram o backup/sincronização de prontuários.

## Validação e APK

- `ci.yml`: testes JVM e lint de debug/release, APKs de ambas as variantes e inspeção de permissões efetivas (zero INTERNET). Executa somente com permissão de leitura: não commita nem publica nada; o release sem assinatura sai como artifact para assinatura privada fora do GitHub.
- `testar-criptografia-android.yml`: integração em emulador Android 35 para cofre, backup, privacidade, agenda e transações de sincronização. Exige os testes esperados e recusa falhas/ignorados.
- `compilar-apk-final.yml`: **manual**, repete os testes instrumentados, testes JVM e lint release antes de assinar. Precisa de chave permanente fornecida pelo proprietário; não cria nem altera segredos automaticamente. Gera artefato privado, sem publicar release ou instalar em aparelhos.

A assinatura usa os segredos `PSICOAGENDA_KEYSTORE_BASE64`, `PSICOAGENDA_KEYSTORE_PASSWORD`, `PSICOAGENDA_KEY_ALIAS` e `PSICOAGENDA_KEY_PASSWORD`. Nunca enviar esses valores em chat nem versionar o keystore. A cópia temporária da chave é removida ao terminar a assinatura.

Resultado de distribuição: [docs/DISTRIBUICAO_V015.md](docs/DISTRIBUICAO_V015.md). Base funcional anterior: [docs/REVISAO_V014.md](docs/REVISAO_V014.md). Critérios físicos restantes: [docs/CRITERIOS_LIBERACAO_CLINICA.md](docs/CRITERIOS_LIBERACAO_CLINICA.md). Os testes físicos devem usar primeiro dados fictícios.

## Distribuição 0.15 RC1

A versão de distribuição foi compilada, assinada e validada em debug e release, incluindo 9 execuções Android aprovadas em layouts de celular e tablet emulados. A assinatura privada usa a identidade documentada em [docs/ASSINATURA_APK.md](docs/ASSINATURA_APK.md), com reserva permanente do proprietário. Consulte o resultado final em [docs/DISTRIBUICAO_V015.md](docs/DISTRIBUICAO_V015.md). Testes físicos continuam separados de testes de emulador.
