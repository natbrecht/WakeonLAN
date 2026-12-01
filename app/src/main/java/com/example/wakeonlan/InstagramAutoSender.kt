package com.example.wakeonlan

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast

/**
 * Coordinates one-shot Instagram DM dispatches triggered by the WAKE button or widget,
 * and hands the pending payload to [InstagramAccessibilityService].
 */
object InstagramAutoSender {

    private const val INSTAGRAM_PACKAGE = "com.instagram.android"
    private const val TIMEOUT_MS = 12_000L

    enum class Stage {
        IDLE,
        WAITING_FOR_THREAD,
        TEXT_ENTERED
    }

    @Volatile
    var targetUsername: String = ""
        private set

    @Volatile
    var messageToSend: String = ""
        private set

    @Volatile
    var expiresAtMillis: Long = 0L
        private set

    @Volatile
    var stage: Stage = Stage.IDLE

    @Volatile
    var lastActionMillis: Long = 0L

    val isActive: Boolean
        get() = stage != Stage.IDLE && SystemClock.uptimeMillis() < expiresAtMillis

    fun clear() {
        stage = Stage.IDLE
        targetUsername = ""
        messageToSend = ""
        expiresAtMillis = 0L
    }

    /**
     * Normalizes an Instagram handle or URL into a clean username without '@'.
     */
    fun normalizeUsername(raw: String): String {
        var cleaned = raw.trim()
        cleaned = cleaned.removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .removePrefix("ig.me/m/")
            .removePrefix("instagram.com/_u/")
            .removePrefix("instagram.com/")
            .trim('/')
        val slashIdx = cleaned.indexOf('/')
        if (slashIdx >= 0) {
            cleaned = cleaned.substring(0, slashIdx)
        }
        val queryIdx = cleaned.indexOf('?')
        if (queryIdx >= 0) {
            cleaned = cleaned.substring(0, queryIdx)
        }
        return cleaned.removePrefix("@").trim()
    }

    /**
     * Checks whether [InstagramAccessibilityService] is enabled in system Accessibility settings.
     */
    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expected = ComponentName(context, InstagramAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        return enabledServices.split(':')
            .mapNotNull { ComponentName.unflattenFromString(it) }
            .any { it == expected }
    }

    /**
     * Launches the Instagram Direct thread for [rawUsername] and arms the accessibility auto-sender.
     */
    fun trigger(context: Context, rawUsername: String, message: String): Boolean {
        val username = normalizeUsername(rawUsername)
        val text = message.trim()
        if (username.isEmpty() || text.isEmpty()) return false

        // Always copy message to clipboard as an instant fallback
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Instagram Wake Message", text))
        } catch (_: Exception) {
        }

        // Arm the one-shot accessibility state for 12 seconds
        targetUsername = username
        messageToSend = text
        stage = Stage.WAITING_FOR_THREAD
        lastActionMillis = 0L
        expiresAtMillis = SystemClock.uptimeMillis() + TIMEOUT_MS

        if (!isAccessibilityServiceEnabled(context)) {
            Toast.makeText(
                context.applicationContext,
                context.getString(R.string.ig_accessibility_fallback_toast),
                Toast.LENGTH_LONG
            ).show()
        }

        return try {
            val dmUri = Uri.parse("https://ig.me/m/$username")
            val igIntent = Intent(Intent.ACTION_VIEW, dmUri).apply {
                setPackage(INSTAGRAM_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            try {
                context.startActivity(igIntent)
            } catch (_: Exception) {
                // Fallback if Instagram package isn't resolved directly
                val browserIntent = Intent(Intent.ACTION_VIEW, dmUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            clear()
            false
        }
    }
}
