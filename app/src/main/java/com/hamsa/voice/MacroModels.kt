package com.hamsa.voice

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class MacroActionType(val labelAr: String) {
    FLASHLIGHT_ON("تشغيل الفلاش"),
    FLASHLIGHT_OFF("إطفاء الفلاش"),
    OPEN_CAMERA("فتح الكاميرا للتصوير"),
    SILENT_MODE("تفعيل الوضع الصامت"),
    NORMAL_MODE("إرجاع الصوت للوضع العام"),
    START_TIMER("تشغيل مؤقت"),
    OPEN_WHATSAPP_MSG("تجهيز رسالة واتساب"),
    OPEN_MAPS("فتح الخرائط والملاحة"),
    OPEN_GAME("فتح لعبة أو مشغل الألعاب"),
    SPEAK("نطق رسالة صوتية")
}

data class MacroStep(
    val type: MacroActionType,
    val param: String = ""
)

data class VoiceMacro(
    val id: String,
    val name: String,
    val triggers: List<String>,
    val description: String,
    val steps: List<MacroStep>,
    val isCustom: Boolean = false
)

data class ExecutionLogItem(
    val id: Long,
    val title: String,
    val detail: String,
    val success: Boolean,
    val timestamp: String
)

object MacroRepository {
    private const val PREFS_NAME = "hamsa_macros_prefs"
    private const val KEY_CUSTOM_MACROS = "custom_macros_v1"

    fun defaultMacros(): List<VoiceMacro> = listOf(
        VoiceMacro(
            id = "focus_mode",
            name = "وضع التركيز",
            triggers = listOf("وضع التركيز", "التركيز", "مذاكرة", "بومودورو", "focus"),
            description = "كتم الصوت + تشغيل مؤقت 25 دقيقة + رسالة تحفيزية",
            steps = listOf(
                MacroStep(MacroActionType.SILENT_MODE),
                MacroStep(MacroActionType.START_TIMER, "25"),
                MacroStep(MacroActionType.SPEAK, "تم تفعيل وضع التركيز لمدة خمس وعشرين دقيقة")
            )
        ),
        VoiceMacro(
            id = "drive_mode",
            name = "وضع القيادة",
            triggers = listOf("وضع القيادة", "القيادة", "خروج", "سفر", "drive"),
            description = "رفع الصوت + فتح الخرائط + تجهيز رسالة «أنا في الطريق»",
            steps = listOf(
                MacroStep(MacroActionType.NORMAL_MODE),
                MacroStep(MacroActionType.OPEN_MAPS),
                MacroStep(MacroActionType.SPEAK, "تم تفعيل وضع القيادة وفتح الخرائط")
            )
        ),
        VoiceMacro(
            id = "photo_mode",
            name = "وضع التصوير",
            triggers = listOf("وضع التصوير", "صور", "التقط صورة", "كاميرا", "camera"),
            description = "فتح الكاميرا مباشرة لالتقاط صورة",
            steps = listOf(
                MacroStep(MacroActionType.OPEN_CAMERA),
                MacroStep(MacroActionType.SPEAK, "تم فتح الكاميرا")
            )
        ),
        VoiceMacro(
            id = "play_mode",
            name = "وضع اللعب",
            triggers = listOf("وضع اللعب", "العب", "لعبة", "العاب", "play"),
            description = "تفعيل الصامت للإشعارات + فتح لعبة مثبتة على الهاتف",
            steps = listOf(
                MacroStep(MacroActionType.SILENT_MODE),
                MacroStep(MacroActionType.OPEN_GAME),
                MacroStep(MacroActionType.SPEAK, "استمتع باللعب")
            )
        ),
        VoiceMacro(
            id = "sleep_mode",
            name = "وضع النوم",
            triggers = listOf("وضع النوم", "نوم", "تصبح على خير", "sleep"),
            description = "إطفاء الفلاش + كتم الصوت + توديع صوتي",
            steps = listOf(
                MacroStep(MacroActionType.FLASHLIGHT_OFF),
                MacroStep(MacroActionType.SILENT_MODE),
                MacroStep(MacroActionType.SPEAK, "تصبح على خير، تم كتم الصوت")
            )
        )
    )

    fun loadCustomMacros(context: Context): List<VoiceMacro> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CUSTOM_MACROS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<VoiceMacro>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val triggersArr = obj.getJSONArray("triggers")
                val triggers = List(triggersArr.length()) { idx -> triggersArr.getString(idx) }
                val stepsArr = obj.getJSONArray("steps")
                val steps = mutableListOf<MacroStep>()
                for (j in 0 until stepsArr.length()) {
                    val sObj = stepsArr.getJSONObject(j)
                    val type = runCatching {
                        MacroActionType.valueOf(sObj.getString("type"))
                    }.getOrNull() ?: continue
                    steps.add(MacroStep(type, sObj.optString("param", "")))
                }
                list.add(
                    VoiceMacro(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        triggers = triggers,
                        description = obj.optString("description", "أمر مركب مخصص"),
                        steps = steps,
                        isCustom = true
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomMacros(context: Context, macros: List<VoiceMacro>) {
        val arr = JSONArray()
        macros.filter { it.isCustom }.forEach { macro ->
            val obj = JSONObject().apply {
                put("id", macro.id)
                put("name", macro.name)
                put("description", macro.description)
                put("triggers", JSONArray(macro.triggers))
                put("steps", JSONArray().apply {
                    macro.steps.forEach { step ->
                        put(JSONObject().apply {
                            put("type", step.type.name)
                            put("param", step.param)
                        })
                    }
                })
            }
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_MACROS, arr.toString())
            .apply()
    }
}
