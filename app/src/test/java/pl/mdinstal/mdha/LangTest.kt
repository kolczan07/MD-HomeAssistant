package pl.mdinstal.mdha

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LangTest {
    @After
    fun reset() {
        Lang.code = "pl"
    }

    @Test
    fun polishIsTheDefaultAndStaysUntouched() {
        Lang.code = "pl"
        assertEquals("Zapisz", Lang.tr("Zapisz"))
        assertEquals("Tryb: Grzanie", Lang.tr("Tryb: %s", "Grzanie"))
    }

    @Test
    fun englishTranslatesKnownTextsAndFormats() {
        Lang.code = "en"
        assertEquals("Save", Lang.tr("Zapisz"))
        assertEquals("Mode: Heating", Lang.tr("Tryb: %s", Lang.tr("Grzanie")))
        assertEquals("On · 50%", Lang.tr("Włączone · %d%%", 50))
    }

    @Test
    fun unknownTextFallsBackToPolish() {
        Lang.code = "en"
        assertEquals("Coś nowego", Lang.tr("Coś nowego"))
    }

    @Test
    fun everyTranslationKeepsThePlaceholders() {
        val placeholders = Regex("%[sd]|%%")
        for ((polish, english) in Lang.EN) {
            assertEquals(
                "Placeholders differ for: $polish",
                placeholders.findAll(polish).map { it.value }.sorted().toList(),
                placeholders.findAll(english).map { it.value }.sorted().toList(),
            )
            assertNotEquals("Empty translation for: $polish", "", english)
        }
    }
}
