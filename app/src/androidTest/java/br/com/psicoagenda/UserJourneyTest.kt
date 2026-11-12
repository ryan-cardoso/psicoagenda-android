package br.com.psicoagenda

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.ui.semantics.SemanticsActions
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** O Orchestrator oferece instalação limpa por teste, nunca dados de outra usuária. */
@RunWith(AndroidJUnit4::class)
class UserJourneyTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val password = "Senha-ficticia-jornada-2026"

    private fun tap(label: String) {
        ui.onNode(hasText(label) and hasClickAction()).performClick()
    }
    private fun waitFor(label: String) {
        ui.waitUntil(timeoutMillis = 60000) {
            ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
    }
    private fun submit(label: String, scroll: Boolean = false) {
        val button = ui.onNode(hasText(label) and hasClickAction())
        if (scroll) button.performScrollTo()
        // A ação acessível do Compose não depende de escolher a janela do IME.
        button.assertIsDisplayed().assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
    }
    private fun showPatient(name: String) {
        // A navegação pode terminar antes da primeira emissão assíncrona do Room.
        // Procurar e rolar até o registro real; ausência permanente continua falhando.
        var lastFailure: AssertionError? = null
        try {
            ui.waitUntil(timeoutMillis = 60000) {
                try {
                    ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(name))
                    ui.onNodeWithText(name).assertIsDisplayed()
                    true
                } catch (error: AssertionError) {
                    lastFailure = error
                    false
                }
            }
        } catch (error: Throwable) {
            ui.onRoot(useUnmergedTree = true).printToLog("PsicoAgenda-CI")
            throw AssertionError("Registro não apareceu após carregar o banco: $name", lastFailure ?: error)
        }
    }
    private fun createPatient(name: String) {
        ui.onNode(hasText("Novo", substring = true) and hasClickAction()).performClick()
        ui.onNode(hasText("Nome completo") and hasSetTextAction()).performTextInput(name)
        submit("Salvar")
        waitFor("Paciente salvo neste aparelho.")
        ui.waitUntil(timeoutMillis = 15000) {
            ui.onAllNodesWithText("Paciente salvo neste aparelho.").fetchSemanticsNodes().isEmpty()
        }
        showPatient(name)
    }
    private fun unlock() {
        waitFor("Desbloquear dados locais")
        ui.onNode(hasText("Senha") and hasSetTextAction()).performTextInput(password)
        submit("Desbloquear", scroll = true)
        waitFor("Pacientes")
    }
    @Test fun userCanCreateVaultNavigateAndRecoverSession() {
        ui.onNode(hasText("Nova senha") and hasSetTextAction()).performTextInput(password)
        ui.onNode(hasText("Confirmar senha") and hasSetTextAction()).performTextInput(password)
        submit("Criar cofre", scroll = true)
        waitFor("Olá!")

        tap("Pacientes")
        createPatient("Paciente Interface")
        tap("Agenda")
        tap("Mês")
        ui.onNode(hasText("Mês") and hasClickAction()).assertIsSelected()
        tap("Semana")
        ui.onNode(hasText("Semana") and hasClickAction()).assertIsSelected()
        tap("Financeiro")
        for (period in listOf("Dia", "Semana", "Mês", "Ano")) {
            ui.onNode(hasText(period) and hasClickAction()).performScrollTo().performClick().assertIsSelected()
        }
        ui.onNodeWithText("A receber").assertExists()

        // Recriar Activity exige autenticar novamente, preservando os registros.
        ui.activityRule.scenario.recreate()
        unlock()
        tap("Pacientes")
        showPatient("Paciente Interface")
        createPatient("Paciente Após Reabertura")
        showPatient("Paciente Interface")

        tap("Mais")
        ui.onNodeWithText("Configurações e backup", substring = true).performScrollTo().performClick()
        waitFor("Configurações")
        val lockButton = hasText("Bloquear aplicativo agora", substring = true) and hasClickAction()
        try {
            ui.waitUntil(timeoutMillis = 15000) { ui.onAllNodes(lockButton).fetchSemanticsNodes().isNotEmpty() }
        } catch (error: Throwable) {
            ui.onRoot(useUnmergedTree = true).printToLog("PsicoAgenda-CI")
            throw error
        }
        ui.onNode(lockButton).performScrollTo().performClick()
        unlock()
        tap("Pacientes")
        showPatient("Paciente Após Reabertura")
        createPatient("Paciente Após Bloqueio")
        showPatient("Paciente Interface")
    }
}
