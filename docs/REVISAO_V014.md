# Revisão de conclusão funcional — 12/11/2026

Repositório privado: https://github.com/praimoshutsik/psicoagenda-android

## Alterações

- Agenda semanal agora lista os sete dias, em ordem cronológica, incluindo bloqueios; cada consulta mostra sua data. Calendário mensal continua selecionando o dia.
- Financeiro agora permite dia, semana, mês e ano, com navegação por período. Recebimentos seguem a data real de pagamento; a receber representa o saldo de agendadas/confirmadas/pendentes, realizadas e faltas cobradas; pendência já devida aparece separadamente. Canceladas, remarcadas, aguardando nova data e faltas sem cobrança não inflam a previsão.
- Pacientes arquivados podem ser consultados em filtro próprio, mantendo o histórico.
- Sugestões usam minutos inteiros, sem virar o relógio após meia-noite. Na remarcação respeitam o expediente configurado e filtram horários passados antes de limitar as sugestões.
- Prévia da sincronização é recalculada após cada escolha de conflito e somente permite aplicar um resultado válido. A revalidação transacional final permanece.
- Personalização permite rolagem em telas menores; seletores financeiros também permitem rolagem horizontal.
- Versão 0.14.0-validacao, código 10. Workflow de compilação passa a exigir lint. Alterações em qualquer área do app acionam testes instrumentados.
- Fluxo manual de APK assinado preparado sem configurar segredos, executar assinatura, publicar release ou instalar.

## Testes desta revisão

Aguardando confirmação dos resultados do CI antes de concluir este relatório.

## Limites que não podem ser encerrados apenas no GitHub

- Conexão Nearby física tablet↔celular, permissões, interrupção e reconexão, transferência nos dois sentidos.
- Biometria forte física, cadastro/remoção de digitais e recuperação pela senha.
- Entrega de notificação pelo Android real, incluindo reinício, economia de bateria e app fechado. Alarmes são inexatos e planejam até 80 compromissos dentro de 60 dias; abrir o app recalcula o plano.
- Usabilidade física em tablet/celular, orientação e letras ampliadas. Não foi executado teste automatizado de interação Compose nesta revisão.
- Assinatura permanente: código suporta assinatura e há workflow manual, mas esta revisão não inspeciona/configura segredos nem atesta a existência de uma chave permanente. O novo workflow de release não foi executado.

Não há necessidade de instalar Android Studio pelo usuário. Testes físicos e assinatura de distribuição devem acontecer somente na etapa final, após a revisão de código. Um APK debug gerado pelo CI não comprova por si só prontidão para uso clínico.
