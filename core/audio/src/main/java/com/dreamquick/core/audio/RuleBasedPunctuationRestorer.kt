package com.dreamquick.core.audio

import com.dreamquick.core.domain.transcript.PunctuationRestorer
import com.dreamquick.core.domain.transcript.SpeechPause

/** Adds reading cues only. Never rewrites, translates, or capitalizes recognized words. */
class RuleBasedPunctuationRestorer : PunctuationRestorer {
    override fun restore(text: String): String = restore(text, emptyList())

    override fun restore(text: String, pauses: List<SpeechPause>): String {
        val quiet = pauses.associate { it.offset to it.durationMs }
        val result = StringBuilder(text.length)
        val run = Run()
        var end = 0
        for (match in TOKEN.findAll(text)) {
            val start = match.range.first
            val token = match.value
            val space = text.substring(end, start)
            val word = token[0].isLetterOrDigit() || token.length > 1
            val boundary = when {
                '\n' in space || '\r' in space -> {
                    run.newParagraph()
                    space
                }
                !word -> space
                else -> run.boundary(text, start, token, quiet[start] ?: 0) ?: space
            }
            result.append(boundary).append(token)
            run.record(token, word)
            end = match.range.last + 1
        }
        if (run.previous.isNotBlank() && run.previous.last() !in ENDINGS && !run.previous.isAddress()) {
            if (run.hasHan && run.previous.last() !in "吗呢么") result.append('。')
            if (!run.hasHan && (run.sentence >= 8 || (run.sentence >= 2 && end >= 32))) result.append('.')
        }
        return result.toString().trim()
    }

    // Count Han characters and whole English words. Length controls the strength of
    // a plausible boundary. Without a cue, only wrap the text, never guess a full stop.
    private class Run {
        var previous = ""
        var hasHan = false
        var sentence = 0
        private var clause = 0
        private var paragraph = 0

        fun newParagraph() {
            paragraph = 0
            previous = ""
            finishSentence()
        }

        private fun finishSentence() {
            hasHan = false
            clause = 0
            sentence = 0
        }

        fun record(token: String, word: Boolean) {
            if (word) {
                val han = Character.UnicodeScript.of(token.codePointAt(0)) == Character.UnicodeScript.HAN
                val weight = if (han) 1 else 2
                hasHan = hasHan || han
                clause += weight
                sentence += weight
                paragraph += weight
            } else if (token[0] in STOPS) {
                finishSentence()
            } else if (token[0] in ENDINGS) {
                clause = 0
            }
            previous = token
        }

        fun boundary(text: String, start: Int, token: String, pause: Int): String? {
            if (previous.isEmpty()) return null
            if (paragraph >= 48 && previous.last() in STOPS) {
                newParagraph()
                return "\n\n"
            }
            val likelyName = previous.first().isUpperCase() && token.first().isUpperCase()
            if (paragraph >= 108 || (!likelyName && paragraph >= 96) || (paragraph >= 72 && previous.last() in ENDINGS)) {
                newParagraph()
                return "\n"
            }
            if (clause < 4 || previous.last() in OPENERS) return null
            if (previous.lowercase() in JOINERS && !ZH_CONTRAST.matchesAt(text, start)) return null
            val lower = token.lowercase()
            if (previous.last().isDigit() && token.first() in "年月日号点分秒元块公里米层楼个") return null
            val changeOfLanguage = clause >= 6 && if (hasHan) {
                token.first() < '\u0080' && EN_OPENING.matchesAt(text, start)
            } else {
                previous.last().isLetter() && token in ZH_PRONOUNS
            }
            val scene = changeOfLanguage || lower in EN_SCENE || ZH_SCENE.matchesAt(text, start) ||
                (lower == "later" && EN_LATER.matchesAt(text, start))
            val turn = lower in EN_TURN || ZH_TURN.matchesAt(text, start) ||
                (lower == "and" && EN_AND_THEN.matchesAt(text, start)) ||
                (clause >= 16 && lower in EN_CONTINUATION)
            val subject = (clause >= 12 && lower in EN_SUBJECT) || (clause >= 9 && ZH_SUBJECT.matchesAt(text, start))
            if (likelyName && !turn && !scene) return null
            if (!scene && !turn && !subject && pause < 360) return null

            val stop = scene || pause >= 760 ||
                (lower !in EN_CONTINUATION && (sentence >= 30 || paragraph >= 60))
            val paragraphBreak = stop && (paragraph >= 48 || pause >= 1400 || (scene && paragraph >= 36))
            val mark = when {
                hasHan -> if (stop) "。" else "，"
                else -> if (stop) "." else ","
            }
            if (paragraphBreak) {
                newParagraph()
                return mark + "\n\n"
            }
            val separator = if (hasHan) mark else "$mark "
            if (stop) finishSentence() else clause = 0
            return separator
        }
    }

    private companion object {
        const val STOPS = "。！？.!?…"
        const val ENDINGS = STOPS + "，；：、,;:\"'”’）)]】》」』"
        const val OPENERS = "“‘（([【《「『"
        // Treat addresses, codes, decimals, personal initials and short quotations as atomic.
        val TOKEN = Regex(
            """(?i:https?://|www\.)[^\s，。！？；]+|[A-Za-z0-9][A-Za-z0-9._%+-]*+@[A-Za-z0-9.-]++""" +
                """|“[^“”\r\n]{1,128}”|"[^"\r\n]{1,128}"|「[^「」\r\n]{1,128}」""" +
                """|(?:Mr|Mrs|Ms|Dr|Prof)\.|[A-Z]\.(?=[ \t]*[A-Z])""" +
                """|[A-Za-z0-9]++(?:[’'._:/-][A-Za-z0-9]++)*+|[^\s\p{Z}]""",
        )
        val ZH_SCENE = Regex("再后来|后来|过了一会|过了很久|没过多久|转眼间|一转眼|画面一转|就在这时|这时候|最后我|等我醒来")
        val ZH_TURN = Regex("""(?:然后|接着|突然|忽然|可是|但是|不过|于是|所以|结果|没想到|却发现|才发现|明天是|首先|那么|直到)(?=[ \t]*[\p{L}\p{N}])""")
        val ZH_CONTRAST = Regex("可是|但是|然后|于是")
        val ZH_SUBJECT = Regex("[我他她]们?(?:又|就|还|在|想|看|听|发现|好像|一直|感觉|开始|走|跑|回|醒|说|告诉)")
        val ZH_PRONOUNS = setOf("我", "他", "她", "你")
        val EN_OPENING = Regex("""(?i)(?:the|a|i|we|he|she|they|it|my|our|this|that)(?:[ \t]+[a-z]+){0,3}[ \t]+(?:was|were|had|has|is|are|am|could|would)\b""")
        val EN_AND_THEN = Regex("""(?i)and[ \t]+then\b""")
        val EN_LATER = Regex("""(?i)later[ \t]+(?:i|we|they|he|she|the)\b""")
        val EN_SCENE = setOf("suddenly", "eventually", "afterwards", "finally", "meanwhile")
        val EN_TURN = setOf("then", "but", "until", "because", "however", "instead")
        val EN_SUBJECT = setOf("i", "we", "he", "she", "they", "everyone")
        val EN_CONTINUATION = setOf("while", "whose", "which", "where")
        val JOINERS = setOf(
            "和", "把", "在", "给", "的", "向", "到", "让", "没", "不", "要", "我", "他", "她", "是", "想", "从", "最",
            "a", "an", "the", "to", "of", "and", "or", "in", "for", "that", "this", "if", "as", "with",
            "was", "is", "were", "are", "had", "not", "never", "could", "would", "should", "thought", "knew", "be",
        )

        fun String.isAddress() = "://" in this || startsWith("www.", true) || '@' in this
    }
}
