# PsicoAgenda — Retomada segura e recuperação por senha

**Status: ambiente de desenvolvimento. Não utilizar pacientes reais.**

## Reforços implementados

- `MainActivity.onCreate`: uma nova Activity não herda uma sessão SQLCipher aberta de uma Activity anterior. O aplicativo fecha o banco, remove fotos carregadas em memória e exige novo desbloqueio.
- `EncryptedDatabaseSmokeTest`: o teste Android inclui uma simulação de configuração biométrica inutilizável. Confirma que o acesso por biometria falha fechado, que a senha principal permite reabrir o cofre e que o paciente de teste permanece no banco.
- O mesmo teste inicia uma nova `MainActivity` após a recuperação e confirma que a chave antiga não está disponível nem pode abrir o banco sem nova senha.
- Nenhum dado real é usado nos testes; as credenciais de exemplo existem apenas no emulador.

## Evidências do GitHub

- Compilação e testes unitários: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43202280849
- Teste Android instrumental: https://github.com/praimoshutsik/psicoagenda-android/actions/runs/43202280759

**Resultado confirmado em 12/11/2026:** compilação aprovada e **6 testes Android instrumentados executados, 0 falhas, 0 ignorados**. O cenário de senha após biometria inválida e fechamento da chave ao criar nova Activity integra o teste `encryptedRoomDatabaseSurvivesLockAndReopen`. Isso é uma simulação no emulador, não um teste físico de impressão digital.

## Limites dos testes

Simular uma credencial biométrica inválida não equivale a autenticar uma pessoa com sensor físico, nem valida todos os dispositivos. Ainda são necessários testes manuais com biometria forte cadastrada e alterada, cancelamento do prompt, perda do sensor e retorno após rotação/encerramento do sistema, sempre com dados fictícios.

### Quando for hora da validação física

1. Criar cofre com senha forte e inserir um cadastro **inteiramente fictício**.
2. Ativar biometria pelo Android com sensor forte e testar um desbloqueio autorizado.
3. Cancelar um prompt biométrico: não pode abrir banco; o campo de senha deve continuar disponível.
4. Alterar o cadastro de digitais; confirmar que a chave biométrica invalida, mas a senha ainda abre o banco e conserva dados.
5. Rotacionar aparelho, trocar de aplicativo e retornar; confirmar que a chave não permanece aberta indevidamente.
6. Após restaurar acesso por senha, ativar biometria novamente e confirmar que novo desbloqueio funciona.
7. Verificar que o cofre se bloqueia após cinco minutos em segundo plano e que nenhuma notificação revela dados clínicos.

**Uso clínico real continua não liberado**, independentemente do sucesso desses testes isolados. Ver também `docs/CRITERIOS_LIBERACAO_CLINICA.md`.
