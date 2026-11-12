package br.com.psicoagenda

import android.view.WindowManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Executa em Android emulado: impede screenshots/tela no seletor de aplicativos.
 * Nao necessita de dados clinicos reais nem abre o cofre.
 */
@RunWith(AndroidJUnit4::class)
class SecurityWindowTest {
    @Test fun screenIsProtectedAgainstScreenshots() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val secure = activity.window.attributes.flags and
                    WindowManager.LayoutParams.FLAG_SECURE != 0
                assertTrue("A tela nao usa FLAG_SECURE", secure)
            }
        }
    }
}
