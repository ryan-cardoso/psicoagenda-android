# PsicoAgenda Android

[![CI](https://github.com/ryan-cardoso/psicoagenda-android/actions/workflows/ci.yml/badge.svg)](https://github.com/ryan-cardoso/psicoagenda-android/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Kotlin%20%7C%20Compose-green.svg)](https://developer.android.com/)
[![Version](https://img.shields.io/badge/Version-0.16.0--rc1-orange.svg)](https://github.com/ryan-cardoso/psicoagenda-android/releases)

> **Aplicativo local para consultório de psicologia** — agenda, financeiro (receitas + despesas + resultado líquido), prontuário administrativo e sincronização ponto a ponto, **sem permissão INTERNET**, sem backend em nuvem e com criptografia de ponta a ponta.

---

## 🎯 Resumo Executivo

Psicólogos precisam gerenciar agenda, financeiro e prontuários sem expor dados sensíveis em servidores de terceiros. O **PsicoAgenda** resolve isso com um aplicativo **100% local** (zero `INTERNET` no manifesto verificado pelo CI), criptografia SQLCipher + Android Keystore + biometria forte, backup portátil AES-GCM (`.psa`), sincronização *offline-first* via Nearby Connections entre aparelhos próximos e conformidade com **LGPD** e resoluções do **CFP**.

---

## 🔒 Privacidade, Segurança e Ética (LGPD / CFP)

| Recurso | Implementação |
|---------|---------------|
| **Zero permissão `INTERNET`** | Manifesto sem `android.permission.INTERNET`; verificado em *toda* execução do CI (`scripts/verificar-permissoes-apk.py`). |
| **Criptografia de dados** | Room + **SQLCipher**; chave aleatória de 256 bits cifrada por **PBKDF2 (600k iterações)** + **Android Keystore** (chave do dispositivo). |
| **Biometria forte opcional** | `BIOMETRIC_STRONG` *per-use*; chave Keystore invalidada ao cadastrar nova biometria; senha mestra sempre disponível. |
| **Proteção de tela** | `FLAG_SECURE` na Activity; capturas de tela e gravação bloqueadas. |
| **Auto-lock** | 5 minutos de inatividade (tempo monotônico `SystemClock.elapsedRealtime`; alterar relógio do sistema não estende sessão). |
| **Backup portátil `.psa`** | Envelope AES-GCM v3 com PBKDF2 (600k), salt/IV aleatórios, AAD fixo; validação obrigatória antes de restaurar; 5 cópias locais automáticas com fallback. |
| **Isolamento clínico/financeiro** | Tabelas `clinical_notes`/`documents` separadas de `appointments`/`payments`/`expenses`; exportações administrativas **nunca** incluem conteúdo clínico. |
| **Modo Discreto (FNV-1a)** | Nomes reais ocultados na UI → código estável de 2 letras derivado do `id` interno (hash FNV-1a 32 bits); impossível vazar parte do nome. |
| **Notificações anônimas** | `NotificationCompat.VISIBILITY_SECRET`; conteúdo visível só após desbloqueio do aparelho. |
| **Recibo sem diagnóstico** | API `ReceiptGenerator` aceita **apenas** campos administrativos (número, data, valor, forma, profissional, pagador). |
| **Lembrete `wa.me/` sem clínico** | Template fixo: data, horário e pedido de confirmação; **nunca** nomes, IDs, valores ou termos clínicos. |
| **CSV BR blindado** | BOM UTF-8, separador `;` e prefixo `'` contra *formula injection* (início com `=`, `+`, `-`, `@`, tab). |
| **Sincronização ponto a ponto** | Nearby Connections (Bluetooth/Wi-Fi Direct); apenas aparelhos **próximos e desbloqueados**; conferência de código visual; transferência cifrada; mesclagem transacional com baseline por fingerprint. |

---

## ✨ Funcionalidades Completas

### Agenda & Pacientes
- Visualizações: dia, semana completa, calendário mensal interativo; navegação por datas antigas.
- Expediente configurável e bloqueios de horário.
- Conflitos recusados em agendamento, edição, remarcação, restauração e mesclagem.
- Recorrências semanais/quinzenais; primeira consulta + próximas 5/10/15; edição futura de série.
- Remarcação: novo horário ou “aguardando definição”; vínculo original↔substituta; sugestões conforme expediente.
- Lembretes: antecedência configurável, avisos discretos, plano cifrado e reagendamento após reinício/fuso.
- Status: agendado, confirmado, pendente, realizado, falta, cancelado, remarcado, aguardando remarcação.
- Histórico por paciente (inclui arquivados); lista de espera.

### Financeiro (Fases 2 + 3)
- **Receitas**: por data de pagamento; saldo previsto e saldo já devido; pagamentos parciais; faltas cobradas só por escolha explícita.
- **Despesas** do consultório: 6 categorias fixas (Aluguel, CRP, Supervisão, Internet/Telefone, Plataformas, Outros); valores em centavos; somas com detecção de estouro (`Math.addExact`/`subtractExact`).
- **Resultado líquido do período**: `recebido − despesas` (pode ser negativo).
- Fechamento mensal preservado (snapshot imutável); relatórios anuais.

### Prontuário Administrativo
- Notas de evolução por paciente/apointment; revisões versionadas (auditoria).
- Documentos anexados (criptografados pelo banco).
- **Exportações**: PDF/CSV mensais, resumo anual, recibo administrativo (texto/PDF) **sem diagnóstico**.

### Personalização & Acessibilidade
- Cores por paciente, tema claro/escuro, cor principal livre (paleta Índigo `#5967A8`).
- **Nova paleta opcional Verde-Petróleo `#0F5C5C`** (WCAG AA verificado em teste JVM): neutros sálvia/areia, contraste ≥ 4,5:1 em todos os pares texto/fundo (claro e escuro).
- Perfil profissional e fundo cifrados; preferências visuais locais ao aparelho.

### Segurança & Backup
- Room/SQLCipher + Keystore + biometria forte opcional.
- `FLAG_SECURE`, auto-lock 5 min, zero `INTERNET`, `allowBackup=false`, `usesCleartextTraffic=false`.
- Backup portátil `.psa` AES-GCM (senha própria, validação prévia, 5 cópias locais, fallback).
- Sincronização manual, bidirecional, apenas aparelhos próximos; conferência de código; mesclagem transacional.

---

## 🏗️ Arquitetura

```mermaid
flowchart LR
    UI[Compose UI\nScreens, ViewModels] --> Domain[Domain / Regras Puras\nAppointmentPolicy, FinancialRules,\nExpenseRules, DiscreetMode,\nReceiptRules, WhatsAppReminder]
    Domain --> Repo[Repositories\nAppRepository]
    Repo --> DB[(Room / SQLCipher\nEntidades: patients, appointments,\npayments, expenses, clinical_notes,\ndocuments, audit_events...)]
    Repo --> Backup[Backup AES-GCM\nPortableBackupCipher (.psa v3)\nLocalBackupSelector (5 cópias + fallback)]
    Repo --> Export[Exportações Seguras\nReportExporter (PDF/CSV BR),\nReceiptGenerator (texto/PDF)]
    Repo --> Sync[Nearby Sync\nSyncMergeEngine, SyncSessionGate]
    UI --> Notify[Notificações\nReminderScheduler, BootReceiver,\nWhatsAppReminder (wa.me)]
    UI --> Security[Security\nSecureVault, BiometricVault,\nLockPolicy (5 min), FLAG_SECURE]
```

- **Camada pura (Domain)**: zero dependências Android; 100% testável em JVM (90+ testes unitários).
- **Repositório**: única fonte de verdade; expõe `Flow`/`suspend` para UI.
- **Persistência**: Room + SQLCipher; migrações versionadas; índices otimizados.
- **Backup/Export**: criptografia AES-GCM autônoma (JVM + Android); formatos `.psa`, PDF, CSV BR.
- **Sincronização**: Nearby Connections; handshake com código visual; baseline por fingerprint; mesclagem *last-write-wins* por entidade com preservação de conflitos.

---

## 🖼️ Visuais / Interface

> **Nota:** As imagens abaixo são **ilustrações/prévia** do estado atual do código. **Prints reais de aparelho físico serão adicionados após a validação final em dispositivo.**

| Tela | Descrição |
|------|-----------|
| ![Desbloqueio](docs/screenshots/unlock-preview.png) | *Ilustração* — Tela de desbloqueio com aviso ético: “Aplicativo em validação — não inserir prontuários reais antes de testes em aparelho físico”. |
| ![Agenda Mensal](docs/screenshots/calendar-preview.png) | *Ilustração* — Calendário mensal interativo com navegação por datas antigas. |
| ![Financeiro](docs/screenshots/finance-preview.png) | *Ilustração* — Resumo financeiro: recebido, previsto, devido, despesas e **resultado líquido**. |
| ![Modo Discreto](docs/screenshots/discreet-preview.png) | *Ilustração* — Modo Discreto ativo: pacientes exibidos como “Paciente QF” (FNV-1a do `id`). |
| ![Paleta Petróleo](docs/screenshots/petroleo-preview.png) | *Ilustração* — Paleta Verde-Petróleo `#0F5C5C` (WCAG AA) ao lado da padrão Índigo `#5967A8`. |
| ![Recibo](docs/screenshots/receipt-preview.png) | *Ilustração* — Recibo administrativo (texto/PDF) sem qualquer dado clínico. |

> Se a pasta `docs/screenshots/` não existir ou estiver vazia, trata-se de ilustrações conceituais. Prints reais serão anexados após a conferência física (critérios em `docs/CRITERIOS_LIBERACAO_CLINICA.md`).

---

## 🧪 Como Testar / Baixar o APK

### Via GitHub Actions (Recomendado)
1. Acesse a aba **Actions** do repositório: https://github.com/ryan-cardoso/psicoagenda-android/actions
2. Clique no workflow **`PsicoAgenda - CI`** (arquivo `.github/workflows/ci.yml`).
3. Escolha a execução mais recente **verde** (ex.: commit `f10b163`, runs `51403548186` e `51403548202`).
4. Na seção **Artifacts**, baixe:
   - `PsicoAgenda-APK-TESTES` → `app-debug.apk` (para testes em emulador/dispositivo).
   - `PsicoAgenda-APK-RELEASE-NAO-ASSINADO` → `app-release-unsigned.apk` (para assinatura privada posterior).
5. Instale no dispositivo: `adb install app-debug.apk`.

### Compilação Local
```bash
# Requisitos: JDK 17, Android SDK 36 (platforms;android-36 + build-tools;36.0.0)
./gradlew :app:assembleDebug :app:assembleRelease
# APKs em app/build/outputs/apk/debug|release/
```

### Documentos de Referência
- **Licença**: [MIT](LICENSE)
- **Validação de Segurança**: [`docs/VALIDACAO_SEGURANCA.md`](docs/VALIDACAO_SEGURANCA.md)
- **Critérios de Liberação Clínica**: [`docs/CRITERIOS_LIBERACAO_CLINICA.md`](docs/CRITERIOS_LIBERACAO_CLINICA.md)
- **Distribuição 0.15**: [`docs/DISTRIBUICAO_V015.md`](docs/DISTRIBUICAO_V015.md)

---

> ⚠️ **Aviso Ético Importante**  
> Este aplicativo **ainda está em validação**. **Não insira prontuários reais** antes de:
> 1. Testar em **aparelho físico** da profissional (proximidade, biometria, entrega de notificações, sincronização Nearby).
> 2. Confirmar os critérios em `docs/CRITERIOS_LIBERACAO_CLINICA.md`.
> 3. Usar **apenas dados fictícios** durante os testes iniciais.
> 
> O GitHub armazena **somente código e dados fictícios de teste**. Nenhum dado clínico real sai do dispositivo da usuária.

---

## ✅ Resultados Reais do CI (Commit `f10b163`)

| Workflow | Run ID | Status | Cobertura |
|----------|--------|--------|-----------|
| **`ci.yml`** (build, testes JVM, lint debug/release, verificação zero `INTERNET`, APKs debug + release unsigned) | `51403548186` | ✅ **Success** | Compilação, testes unitários (JVM), lint, APKs, verificação de permissões |
| **`testar-criptografia-android.yml`** (integração em emulador Android 35: cofre, backup, privacidade, agenda, sincronização) | `51403548202` | ✅ **Success** | Testes instrumentados reais em emulador API 35 (KVM), suíte completa de criptografia/segurança |

> Ambos os workflows são **somente leitura** (`contents: read`, `persist-credentials: false`): não cometem, não publicam e não alteram o repositório. O release assinado é gerado **apenas** pelo workflow manual `compilar-apk-final.yml` com chave permanente fornecida pelo proprietário (fora do GitHub).

---

## 📄 Licença

[MIT](LICENSE) — Uso livre, inclusive comercial, com preservação de atribuição e aviso de licença.

---

## 🔧 Topics Sugeridos para a Seção *About* do GitHub

```
android, kotlin, compose, sqlcipher, security, privacy, lgpd, cfp, psychology, practice-management, offline-first, nearby-connections, aes-gcm, biometric, portfolio
```

## 📝 Descrição Curta para *About*

> Aplicativo local para consultório de psicologia: agenda, financeiro (receitas + despesas + resultado líquido), prontuário administrativo e sincronização ponto a ponto — **sem INTERNET**, com SQLCipher + Keystore + biometria, backup AES-GCM portátil, Modo Discreto (FNV-1a), paleta acessível (WCAG AA) e conformidade LGPD/CFP.