package io.github.vocalane.audio

import java.text.Normalizer
import java.util.Locale

/** Understands the driver's spoken answer to "send the voice message?", in any of the app's languages. */
object VoiceAnswer {
    enum class Answer { YES, NO, REPLAY }

    private val REPLAY = setOf("riascolta", "riascoltare", "ascolta", "ascoltare", "ripeti", "risenti", "replay", "listen", "play",
        "escuchar", "escucha", "repetir", "repite", "anhoren", "wiederholen", "ecouter", "ecoute", "reecouter", "repeter", "ouvir", "ouca", "escutar", "repita")
    private val NO = setOf("no", "annulla", "cancella", "elimina", "lascia", "cancel", "stop", "nope", "delete",
        "non", "don", "dont", "not", "cancelar", "cancela", "borrar", "nein", "nicht", "abbrechen", "loschen", "annuler", "annule", "pas", "supprimer", "nao", "apagar")
    private val YES = setOf("si", "invia", "inviare", "manda", "mandalo", "invialo", "ok", "okay", "certo", "vai", "yes", "yeah", "yep", "send", "sure",
        "enviar", "envia", "envialo", "mandar", "claro", "ja", "senden", "sende", "oui", "envoyer", "envoie", "envoyez", "sim", "envie", "mande")

    /** Words the speech recognizer should expect. */
    val HINTS: List<String> get() = listOf("sì", "yes", "sí", "ja", "oui", "sim", "não", "anhören", "écouter") + YES + NO + REPLAY

    /** [candidates] are the recognizer's alternatives, best first. Null when none of them is a clear answer. */
    fun match(candidates: List<String>): Answer? {
        for (candidate in candidates) {
            val words = normalize(candidate).split(' ').filter { it.isNotEmpty() }.toSet()
            when {
                words.any { it in REPLAY } -> return Answer.REPLAY
                words.any { it in NO } -> return Answer.NO
                words.any { it in YES } -> return Answer.YES
            }
        }
        return null
    }

    private fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z ]"), " ")
}
