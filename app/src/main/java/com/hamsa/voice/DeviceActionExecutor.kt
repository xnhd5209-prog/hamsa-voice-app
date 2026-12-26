package com.hamsa.voice

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings

data class ActionResult(
    val success: Boolean,
    val messageAr: String
)

class DeviceActionExecutor(
    private val context: Context,
    private val onStartTimer: (Int) -> Unit,
    private val onSpeak: (String) -> Unit
) {
    fun executeStep(step: MacroStep): ActionResult {
        return when (step.type) {
            MacroActionType.FLASHLIGHT_ON -> setFlashlight(true)
            MacroActionType.FLASHLIGHT_OFF -> setFlashlight(false)
            MacroActionType.OPEN_CAMERA -> openCamera()
            MacroActionType.SILENT_MODE -> setSilentMode(true)
            MacroActionType.NORMAL_MODE -> setSilentMode(false)
            MacroActionType.START_TIMER -> {
                val mins = step.param.toIntOrNull()?.coerceIn(1, 180) ?: 25
                onStartTimer(mins)
                ActionResult(true, "تم تشغيل مؤقت لمدة $mins دقيقة")
            }
            MacroActionType.OPEN_WHATSAPP_MSG -> {
                val text = step.param.ifBlank { "مرحباً! أرسلت هذه الرسالة عبر همسة." }
                sendMessageIntent(text)
            }
            MacroActionType.OPEN_MAPS -> openMaps()
            MacroActionType.OPEN_GAME -> openInstalledGame()
            MacroActionType.SPEAK -> {
                val msg = step.param.ifBlank { "تم تنفيذ الأمر" }
                onSpeak(msg)
                ActionResult(true, msg)
            }
        }
    }

    private fun setFlashlight(enable: Boolean): ActionResult {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (cameraId == null) {
                ActionResult(false, "لا يوجد فلاش متاح في هذا الجهاز")
            } else {
                cameraManager.setTorchMode(cameraId, enable)
                ActionResult(true, if (enable) "تم تشغيل الفلاش" else "تم إطفاء الفلاش")
            }
        } catch (e: Exception) {
            ActionResult(false, "تعذر التحكم بالفلاش: ${e.localizedMessage ?: "خطأ"}")
        }
    }

    private fun openCamera(): ActionResult {
        return try {
            val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                ActionResult(true, "تم فتح الكاميرا للتصوير")
            } else {
                val fallback = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                ActionResult(true, "تم فتح الكاميرا")
            }
        } catch (e: Exception) {
            ActionResult(false, "تعذر فتح الكاميرا")
        }
    }

    private fun setSilentMode(silent: Boolean): ActionResult {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            if (!nm.isNotificationPolicyAccessGranted) {
                // Adjust media/ring stream softly and inform user if full DND needs permission
                val targetVol = if (silent) 0 else (audioManager.getStreamMaxVolume(AudioManager.STREAM_RING) * 0.7).toInt()
                audioManager.setStreamVolume(AudioManager.STREAM_RING, targetVol, 0)
                if (silent) {
                    val settingsIntent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(settingsIntent) }
                    return ActionResult(true, "تم خفض الصوت — امنح صلاحية عدم الإزعاج للتحكم الكامل")
                }
                return ActionResult(true, "تم رفع مستوى الصوت")
            }

            audioManager.ringerMode = if (silent) {
                AudioManager.RINGER_MODE_SILENT
            } else {
                AudioManager.RINGER_MODE_NORMAL
            }
            ActionResult(true, if (silent) "تم تفعيل الوضع الصامت" else "تم إرجاع الصوت للوضع العام")
        } catch (e: Exception) {
            ActionResult(false, "تعذر تغيير وضع الصوت")
        }
    }

    private fun sendMessageIntent(text: String): ActionResult {
        return try {
            val waIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (waIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(waIntent)
                ActionResult(true, "تم فتح واتساب مع الرسالة: «$text»")
            } else {
                val shareIntent = Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    },
                    "إرسال عبر"
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(shareIntent)
                ActionResult(true, "تم فتح نافذة الإرسال للرسالة: «$text»")
            }
        } catch (e: Exception) {
            ActionResult(false, "تعذر فتح تطبيق المراسلة")
        }
    }

    private fun openMaps(): ActionResult {
        return try {
            val mapIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(mapIntent)
            ActionResult(true, "تم فتح الخرائط")
        } catch (e: Exception) {
            ActionResult(false, "لم يتم العثور على تطبيق خرائط")
        }
    }

    private fun openInstalledGame(): ActionResult {
        return try {
            val pm = context.packageManager
            val apps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
            val gameApp = apps.firstOrNull { app ->
                val isGameCategory = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    app.category == ApplicationInfo.CATEGORY_GAME
                } else {
                    @Suppress("DEPRECATION")
                    (app.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                }
                isGameCategory && pm.getLaunchIntentForPackage(app.packageName) != null
            }
            if (gameApp != null) {
                val launch = pm.getLaunchIntentForPackage(gameApp.packageName)!!.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val label = pm.getApplicationLabel(gameApp).toString()
                context.startActivity(launch)
                ActionResult(true, "تم فتح لعبة: $label")
            } else {
                // Fallback to YouTube / Play Games if no game installed
                val playGames = pm.getLaunchIntentForPackage("com.google.android.play.games")
                if (playGames != null) {
                    playGames.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(playGames)
                    ActionResult(true, "تم فتح ألعاب Google Play")
                } else {
                    ActionResult(false, "لم يتم العثور على ألعاب مثبتة على الجهاز")
                }
            }
        } catch (e: Exception) {
            ActionResult(false, "تعذر فتح الألعاب")
        }
    }
}
