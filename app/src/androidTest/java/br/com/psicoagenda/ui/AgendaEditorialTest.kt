package br.com.psicoagenda.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class AgendaEditorialTest {
    @get:Rule val compose = createComposeRule()

    @Test fun classicIsDefaultAndChoicePersistsAcrossReaders() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = context.getSharedPreferences("psicoagenda_appearance", Context.MODE_PRIVATE)
        val key = "agenda_editorial"
        val old = if (preferences.contains(key)) preferences.getBoolean(key, false) else null
        try {
            preferences.edit().remove(key).commit()
            assertFalse(AgendaLayoutPreference(context).isEditorial())

            AgendaLayoutPreference(context).selectEditorial(true)
            assertTrue(AgendaLayoutPreference(context).isEditorial())

            AgendaLayoutPreference(context).selectEditorial(false)
            assertFalse(AgendaLayoutPreference(context).isEditorial())
        } finally {
            val edit = preferences.edit()
            if (old == null) edit.remove(key) else edit.putBoolean(key, old)
            edit.commit()
        }
    }

    @Test fun weekStripSelectsPhysicalDatesAcrossMonthAndYearBoundary() {
        val monday = LocalDate.of(2025, 12, 29)
        var chosen = monday
        compose.setContent {
            var selection by remember { mutableStateOf(monday) }
            MaterialTheme {
                LazyColumn(Modifier.fillMaxWidth()) {
                    item {
                        EditorialWeekStrip(selection) {
                            selection = it
                            chosen = it
                        }
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("Dia 29/12/2025").assertIsSelected()
        val nextMonth = compose.onNodeWithContentDescription("Dia 01/01/2026")
        nextMonth.performClick()
        nextMonth.assertIsSelected()
        compose.runOnIdle { assertEquals(LocalDate.of(2026, 1, 1), chosen) }
    }
}
