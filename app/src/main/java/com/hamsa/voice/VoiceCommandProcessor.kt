package com.hamsa.voice

object VoiceCommandProcessor {

    fun normalizeArabic(input: String): String {
        return input
            .trim()
            .lowercase()
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "") // remove tashkeel
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace(Regex("\\s+"), " ")
    }

    sealed class MatchResult {
        data class MacroMatch(val macro: VoiceMacro) : MatchResult()
        data class DirectSteps(val title: String, val steps: List<MacroStep>) : MatchResult()
        data class Unmatched(val rawText: String) : MatchResult()
    }

    fun matchCommand(rawText: String, macros: List<VoiceMacro>): MatchResult {
        val norm = normalizeArabic(rawText)
        if (norm.isBlank()) return MatchResult.Unmatched(rawText)

        // 1. Check multi-step macros first (custom & built-in)
        val matchedMacro = macros.firstOrNull { macro ->
            macro.triggers.any { trigger ->
                val t = normalizeArabic(trigger)
                norm == t || norm.contains(t)
            }
        }
        if (matchedMacro != null) {
            return MatchResult.MacroMatch(matchedMacro)
        }

        // 2. Direct single/smart commands
        if (norm.contains("اطفئ الفلاش") || norm.contains("اطفي الفلاش") || norm.contains("طفي الفلاش") || norm.contains("اغلق الفلاش")) {
            return MatchResult.DirectSteps(
                "إطفاء الفلاش",
                listOf(MacroStep(MacroActionType.FLASHLIGHT_OFF))
            )
        }
        if (norm.contains("فلاش") || norm.contains("ضوء") || norm.contains("كشاف")) {
            return MatchResult.DirectSteps(
                "تشغيل الفلاش",
                listOf(MacroStep(MacroActionType.FLASHLIGHT_ON))
            )
        }
        if (norm.contains("صور") || norm.contains("كاميرا") || norm.contains("التقط")) {
            return MatchResult.DirectSteps(
                "فتح الكاميرا",
                listOf(MacroStep(MacroActionType.OPEN_CAMERA))
            )
        }
        if (norm.startsWith("ارسل") || norm.startsWith("ابعت") || norm.contains("واتساب") || norm.contains("رساله")) {
            val cleanedMsg = rawText
                .replace(Regex("^(أرسل|ارسل|ابعت|رسالة|رساله|واتساب)\\s*"), "")
                .trim()
            return MatchResult.DirectSteps(
                "إرسال رسالة",
                listOf(MacroStep(MacroActionType.OPEN_WHATSAPP_MSG, cleanedMsg))
            )
        }
        if (norm.contains("العب") || norm.contains("لعبه") || norm.contains("العاب")) {
            return MatchResult.DirectSteps(
                "تشغيل لعبة",
                listOf(MacroStep(MacroActionType.OPEN_GAME))
            )
        }
        if (norm.contains("خرائط") || norm.contains("طريق") || norm.contains("موقع")) {
            return MatchResult.DirectSteps(
                "فتح الخرائط",
                listOf(MacroStep(MacroActionType.OPEN_MAPS))
            )
        }
        if (norm.contains("صامت") || norm.contains("كتم") || norm.contains("هدوء")) {
            return MatchResult.DirectSteps(
                "الوضع الصامت",
                listOf(MacroStep(MacroActionType.SILENT_MODE))
            )
        }
        if (norm.contains("عام") || norm.contains("ارفع الصوت") || norm.contains("صوت")) {
            return MatchResult.DirectSteps(
                "الوضع العام",
                listOf(MacroStep(MacroActionType.NORMAL_MODE))
            )
        }
        if (norm.contains("مؤقت") || norm.contains("توقيت") || norm.contains("دقيقه") || norm.contains("دقائق")) {
            val numberMatch = Regex("\\d+").find(norm)
            val mins = numberMatch?.value?.toIntOrNull()?.coerceIn(1, 180) ?: 10
            return MatchResult.DirectSteps(
                "مؤقت $mins دقيقة",
                listOf(
                    MacroStep(MacroActionType.START_TIMER, mins.toString()),
                    MacroStep(MacroActionType.SPEAK, "تم ضبط مؤقت لمدة $mins دقيقة")
                )
            )
        }

        return MatchResult.Unmatched(rawText)
    }
}
