package io.github.vocalane

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import io.github.vocalane.audio.VoiceAnswer

/** Every language must have the same texts as English, with the same placeholders and list lengths. */
class TranslationsTest {
    private val res = File("src/main/res")
    private val languages = res.listFiles { f -> f.name.matches(Regex("values-[a-z]{2}")) }!!.toList()

    /** "name" or "name[index]" to text. */
    private fun texts(folder: File): Map<String, String> = folder.listFiles()!!.filter { it.extension == "xml" }.flatMap { file ->
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        (0 until root.childNodes.length).mapNotNull { root.childNodes.item(it) as? Element }
            .filter { it.getAttribute("translatable") != "false" && it.tagName.startsWith("string") }
            .flatMap { e ->
                val name = e.getAttribute("name")
                val items = e.getElementsByTagName("item")
                if (e.tagName == "string") listOf(name to e.textContent)
                else (0 until items.length).map { "$name[$it]" to items.item(it).textContent }
            }
    }.toMap()

    @Test
    fun translationsAreComplete() {
        val english = texts(File(res, "values"))
        assertTrue(languages.isNotEmpty())
        languages.forEach { folder ->
            val translated = texts(folder)
            assertEquals(folder.name, english.keys, translated.keys)
            english.forEach { (name, text) ->
                val other = translated.getValue(name)
                val holders = Regex("%\\d\\$[a-z]")
                assertEquals("${folder.name} $name", holders.findAll(text).map { it.value }.toList().sorted(),
                    holders.findAll(other).map { it.value }.toList().sorted())
                assertEquals("${folder.name} $name heading", text.count { it == '|' }, other.count { it == '|' })
                assertTrue("${folder.name} $name: unescaped quote", !Regex("(?<!\\\\)['\"]").containsMatchIn(other))
            }
        }
    }

    /** The microphone could hear our own question: it must not contain an answer. */
    @Test
    fun theQuestionIsNotAnAnswer() {
        (languages + File(res, "values")).forEach {
            assertNull(it.name, VoiceAnswer.match(listOf(texts(it).getValue("car_confirm_question"))))
        }
    }
}
