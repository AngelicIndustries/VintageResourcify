package industries.angelic.vintageresourcify.gui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizationTest {
    @Test fun translationsCoverEnglishKeysAndMatchFormatArguments() {
        val directory = File(requireNotNull(javaClass.getResource("/assets/vintage-resourcify/lang")).toURI())
        val reference = readLanguage(directory.resolve("en_US.lang"))
        for (file in directory.listFiles().orEmpty().filter { it.extension == "lang" }) {
            val translations = readLanguage(file)
            assertEquals(file.name, reference.keys, translations.keys)
            for ((key, text) in translations) {
                assertEquals("${file.name} $key", arguments(reference.getValue(key)), arguments(text))
            }
        }
    }

    private fun readLanguage(file: File): Map<String, String> {
        val values = mutableMapOf<String, String>()
        file.forEachLine { line ->
            if (line.isBlank() || line.startsWith('#')) return@forEachLine
            val key = line.substringBefore('=')
            val text = line.substringAfter('=', "")
            assertTrue("${file.name} empty translation for $key", text.isNotBlank())
            assertTrue("${file.name} duplicate $key", values.put(key, text) == null)
        }
        return values
    }

    // Explicit indices allow translators to reorder arguments. Dates can use localized month/day formats.
    private val placeholder = Regex("%(?:([0-9]+)\\$)?,?(t[a-zA-Z]|[sd%])")

    private fun arguments(text: String): List<String> {
        assertTrue("Invalid format in $text", '%' !in placeholder.replace(text, ""))
        var next = 1
        return placeholder.findAll(text).map { match ->
            val (index, conversion) = match.destructured
            if (conversion == "%") "%" else "${index.toIntOrNull() ?: next++}:${conversion.first()}"
        }.sorted().toList()
    }
}
