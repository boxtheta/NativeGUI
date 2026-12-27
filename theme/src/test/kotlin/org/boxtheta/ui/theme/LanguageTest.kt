package org.boxtheta.ui.theme

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithTag
import org.junit.After
import org.junit.Rule
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LanguageTest {
    @get:Rule val rule = createComposeRule()

    private val texts = BtTexts(LanguageTest::class.java, "words")

    @After fun backToEnglish() {
        BtLanguage.current = BtLanguage.ENGLISH
    }

    @Test fun valuesArePutInOnce() {
        assertEquals("Open a.bin", texts.with("open", "name" to "a.bin"))
        assertEquals("2 files in {n} {folder}", texts.count("inFolder", 2, "folder" to "{n} {folder}"))
    }

    @Test fun theNumberChoosesTheForm() {
        assertEquals(listOf("0 files", "1 file", "1,204 files"), listOf(0L, 1L, 1204L).map { texts.count("files", it) })
        BtLanguage.current = "pl"
        assertEquals(listOf("1 plik", "2 pliki", "5 plików", "12 plików", "22 pliki"), listOf(1L, 2, 5, 12, 22).map { texts.count("files", it) })
    }

    @Test fun aTranslationFallsBackToItsLanguageAndToEnglish() {
        BtLanguage.current = "pt-BR"
        assertEquals("Fechar", texts["plain"])
        assertEquals("Only in English", texts["only"])
        assertEquals("1 ficheiros", texts.count("files", 1))
    }

    @Test fun aLanguageThatIsNotThereIsEnglish() {
        BtLanguage.current = "nl"
        assertEquals("Close", texts["plain"])
    }

    @Test fun pseudoLeavesTheValuesAlone() {
        BtLanguage.current = BtLanguage.PSEUDO
        assertEquals("[Öpéñ a.bin···]", texts.with("open", "name" to "a.bin"))
    }

    @Test fun anUnknownKeyFails() {
        assertFailsWith<IllegalStateException> { texts["nothing"] }
    }

    @Test fun numbersFollowTheLanguageAndNotTheComputer() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("1,234,567", BtLanguage.number(1_234_567))
            BtLanguage.current = "de"
            assertEquals("1.234.567", BtLanguage.number(1_234_567))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun theFormsAreThoseOfCldr() {
        fun forms(language: String, vararg numbers: Long) = numbers.map { pluralForm(language, it) }
        assertEquals(listOf("one", "one", "other", "many"), forms("fr", 0, 1, 2, 1_000_000))
        assertEquals(listOf("other", "one", "other"), forms("pt-PT", 0, 1, 2))
        assertEquals(listOf("one", "few", "many", "many", "one"), forms("uk", 1, 3, 5, 11, 21))
        assertEquals(listOf("one", "few", "other"), forms("cs", 1, 4, 5))
        assertEquals(listOf("zero", "one", "two", "few", "many", "other"), forms("ar", 0, 1, 2, 103, 11, 100))
    }

    @Test fun whatIsOnScreenFollowsAChange() {
        rule.setContent { BtTheme(dark = false) { BtText(texts.count("files", 2), Modifier.testTag("text")) } }
        rule.onNodeWithTag("text").assertTextEquals("2 files")
        BtLanguage.current = "pl"
        rule.waitForIdle()
        rule.onNodeWithTag("text").assertTextEquals("2 pliki")
    }
}
