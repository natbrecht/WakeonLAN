package com.example.wakeonlan

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.LinearGradient
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.wakeonlan.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: SharedPreferences

    companion object {
        const val PREFS_NAME = "wol_config"
        const val KEY_MAC = "mac_address"
        const val KEY_IP = "broadcast_ip"
        const val KEY_PORT = "port"
        const val KEY_DEVICE_NAME = "device_name"
        const val KEY_LAST_WAKE = "last_wake"
        const val KEY_IG_MODE = "ig_mode"
        const val KEY_IG_USERNAME = "ig_username"
        const val KEY_IG_MESSAGE = "ig_message"

        val GOLD_COLORS = intArrayOf(
            0xFFFFF3B0.toInt(), // GoldLight
            0xFFFFD700.toInt(), // GoldMain
            0xFFE6B422.toInt(), // GoldDeep
            0xFFB8860B.toInt()  // GoldDark
        )

        fun applyGoldGradient(textView: TextView) {
            textView.post {
                val width = textView.paint.measureText(textView.text.toString()).coerceAtLeast(1f)
                textView.paint.shader = LinearGradient(
                    0f, 0f, width, textView.textSize,
                    GOLD_COLORS, null, Shader.TileMode.CLAMP
                )
                textView.invalidate()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)

        // Display version
        try {
            val versionName = packageManager.getPackageInfo(packageName, 0).versionName
            binding.tvVersion.text = getString(R.string.version_label, versionName)
        } catch (_: Exception) {
            binding.tvVersion.text = getString(R.string.version_label, "1.0")
        }

        val openSettings = {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // Set up settings button & header tap (FastPush style)
        binding.btnSettings.setOnClickListener { openSettings() }
        binding.layoutHeaderTitle.setOnClickListener { openSettings() }

        // Set up WAKE button with animation + vibration
        binding.btnWake.setOnClickListener {
            vibrateShort()
            animateButtonPress()
            triggerWakeAction()
        }

        applyGoldGradient(binding.btnWake)

        // Entry animation
        animateEntry()
    }

    override fun onResume() {
        super.onResume()
        updateTitle()
        updateStatus()
        updateLastWake()
    }

    /**
     * Shows device name in title if configured, otherwise shows app name,
     * along with the FastPush-style gold gradient shader and target subtitle.
     */
    private fun updateTitle() {
        val deviceName = prefs.getString(KEY_DEVICE_NAME, "") ?: ""
        binding.tvTitle.text = (if (deviceName.isNotBlank()) deviceName else getString(R.string.app_name))
            .uppercase(Locale.getDefault())
        applyGoldGradient(binding.tvTitle)

        val igMode = prefs.getBoolean(KEY_IG_MODE, false)
        if (igMode) {
            val rawUser = prefs.getString(KEY_IG_USERNAME, "") ?: ""
            val cleanUser = InstagramAutoSender.normalizeUsername(rawUser)
            val msg = (prefs.getString(KEY_IG_MESSAGE, "") ?: "").trim()
            if (cleanUser.isBlank() || msg.isBlank()) {
                binding.viewStatusDot.setBackgroundResource(R.drawable.bg_status_dot_dim)
                binding.tvTargetSubtitle.text = getString(R.string.subtitle_not_configured_ig)
                binding.tvTargetSubtitle.setTextColor(ContextCompat.getColor(this, R.color.textDim))
            } else {
                binding.viewStatusDot.setBackgroundResource(R.drawable.bg_status_dot_ready)
                val preview = if (msg.length > 22) msg.take(22) + "…" else msg
                binding.tvTargetSubtitle.text = "IG DM · @$cleanUser · \"$preview\"  ⚙"
                binding.tvTargetSubtitle.setTextColor(ContextCompat.getColor(this, R.color.onSurfaceVariant))
            }
        } else {
            val mac = prefs.getString(KEY_MAC, "") ?: ""
            val ip = prefs.getString(KEY_IP, "") ?: ""
            val port = prefs.getInt(KEY_PORT, 9)

            if (mac.isBlank() || ip.isBlank()) {
                binding.viewStatusDot.setBackgroundResource(R.drawable.bg_status_dot_dim)
                binding.tvTargetSubtitle.text = getString(R.string.subtitle_not_configured)
                binding.tvTargetSubtitle.setTextColor(ContextCompat.getColor(this, R.color.textDim))
            } else {
                binding.viewStatusDot.setBackgroundResource(R.drawable.bg_status_dot_ready)
                binding.tvTargetSubtitle.text = "${mac.uppercase(Locale.ROOT)}  ·  $ip:$port  ⚙"
                binding.tvTargetSubtitle.setTextColor(ContextCompat.getColor(this, R.color.onSurfaceVariant))
            }
        }
    }

    /**
     * Shows last wake timestamp in bottom-right.
     */
    private fun updateLastWake() {
        val lastWake = prefs.getLong(KEY_LAST_WAKE, 0L)
        if (lastWake > 0) {
            val formatter = SimpleDateFormat("HH:mm · MMM d", Locale.getDefault())
            val formatted = formatter.format(Date(lastWake)).uppercase(Locale.getDefault())
            binding.tvLastWake.text = getString(R.string.last_wake_label, formatted)
        } else {
            binding.tvLastWake.text = getString(R.string.last_wake_never)
        }
    }

    private fun updateStatus() {
        val igMode = prefs.getBoolean(KEY_IG_MODE, false)
        if (igMode) {
            val cleanUser = InstagramAutoSender.normalizeUsername(prefs.getString(KEY_IG_USERNAME, "") ?: "")
            val msg = (prefs.getString(KEY_IG_MESSAGE, "") ?: "").trim()
            if (cleanUser.isBlank() || msg.isBlank()) {
                binding.tvStatus.text = getString(R.string.status_not_configured_ig)
                binding.tvStatus.setTextColor(ContextCompat.getColor(this, R.color.textDim))
            } else {
                binding.tvStatus.text = getString(R.string.status_ready_ig)
                binding.tvStatus.setTextColor(ContextCompat.getColor(this, R.color.onSurfaceVariant))
            }
        } else {
            val mac = prefs.getString(KEY_MAC, "") ?: ""
            val ip = prefs.getString(KEY_IP, "") ?: ""
            if (mac.isBlank() || ip.isBlank()) {
                binding.tvStatus.text = getString(R.string.status_not_configured)
                binding.tvStatus.setTextColor(ContextCompat.getColor(this, R.color.textDim))
            } else {
                binding.tvStatus.text = getString(R.string.status_ready)
                binding.tvStatus.setTextColor(ContextCompat.getColor(this, R.color.onSurfaceVariant))
            }
        }
    }

    private fun triggerWakeAction() {
        val igMode = prefs.getBoolean(KEY_IG_MODE, false)
        if (igMode) {
            sendInstagramMessage()
        } else {
            sendWakePacket()
        }
    }

    private fun sendInstagramMessage() {
        val rawUser = prefs.getString(KEY_IG_USERNAME, "") ?: ""
        val cleanUser = InstagramAutoSender.normalizeUsername(rawUser)
        val msg = (prefs.getString(KEY_IG_MESSAGE, "") ?: "").trim()

        if (cleanUser.isBlank() || msg.isBlank()) {
            setStatus(getString(R.string.status_not_configured_ig), R.color.statusError)
            return
        }

        setStatus(getString(R.string.status_sending_ig), R.color.goldLight)
        animateGlowPulse()

        lifecycleScope.launch {
            delay(180)
            val launched = InstagramAutoSender.trigger(this@MainActivity, cleanUser, msg)
            if (launched) {
                setStatus(getString(R.string.status_sent_ig), R.color.goldMain)
                prefs.edit().putLong(KEY_LAST_WAKE, System.currentTimeMillis()).apply()
                updateLastWake()
            } else {
                setStatus(getString(R.string.status_error), R.color.statusError)
            }
            delay(3000)
            updateStatus()
        }
    }

    private fun sendWakePacket() {
        val mac = prefs.getString(KEY_MAC, "") ?: ""
        val ip = prefs.getString(KEY_IP, "") ?: ""
        val port = prefs.getInt(KEY_PORT, 9)

        if (mac.isBlank() || ip.isBlank()) {
            setStatus(getString(R.string.status_not_configured), R.color.statusError)
            return
        }

        setStatus(getString(R.string.status_sending), R.color.goldLight)

        lifecycleScope.launch {
            val success = withContext(Dispatchers.IO) {
                WakeOnLan.send(mac, ip, port)
            }

            if (success) {
                setStatus(getString(R.string.status_sent), R.color.goldMain)
                // Save last wake timestamp
                prefs.edit().putLong(KEY_LAST_WAKE, System.currentTimeMillis()).apply()
                updateLastWake()
                // Pulse the glow on success
                animateGlowPulse()
            } else {
                setStatus(getString(R.string.status_error), R.color.statusError)
            }

            // Reset status after 3 seconds
            delay(3000)
            updateStatus()
        }
    }

    private fun setStatus(text: String, colorRes: Int) {
        binding.tvStatus.text = text
        binding.tvStatus.setTextColor(ContextCompat.getColor(this, colorRes))
    }

    /**
     * Short haptic vibration on button press.
     */
    private fun vibrateShort() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(40)
        }
    }

    /**
     * Button press scale-down -> scale-up animation.
     */
    private fun animateButtonPress() {
        val scaleDownX = ObjectAnimator.ofFloat(binding.btnWake, "scaleX", 1f, 0.92f).apply {
            duration = 80
        }
        val scaleDownY = ObjectAnimator.ofFloat(binding.btnWake, "scaleY", 1f, 0.92f).apply {
            duration = 80
        }
        val scaleUpX = ObjectAnimator.ofFloat(binding.btnWake, "scaleX", 0.92f, 1f).apply {
            duration = 300
            interpolator = OvershootInterpolator(2f)
        }
        val scaleUpY = ObjectAnimator.ofFloat(binding.btnWake, "scaleY", 0.92f, 1f).apply {
            duration = 300
            interpolator = OvershootInterpolator(2f)
        }

        AnimatorSet().apply {
            playSequentially(
                AnimatorSet().apply { playTogether(scaleDownX, scaleDownY) },
                AnimatorSet().apply { playTogether(scaleUpX, scaleUpY) }
            )
            start()
        }
    }

    /**
     * Entry fade + scale animation for the button and glow.
     */
    private fun animateEntry() {
        binding.btnWake.alpha = 0f
        binding.btnWake.scaleX = 0.7f
        binding.btnWake.scaleY = 0.7f
        binding.viewGlow.alpha = 0f

        binding.btnWake.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(500)
            .setStartDelay(200)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()

        binding.viewGlow.animate()
            .alpha(0.75f)
            .setDuration(800)
            .setStartDelay(300)
            .start()
    }

    /**
     * Glow pulse animation on successful packet send.
     */
    private fun animateGlowPulse() {
        val scaleX = ObjectAnimator.ofFloat(binding.viewGlow, "scaleX", 1f, 1.35f, 1f).apply {
            duration = 600
        }
        val scaleY = ObjectAnimator.ofFloat(binding.viewGlow, "scaleY", 1f, 1.35f, 1f).apply {
            duration = 600
        }
        val alpha = ObjectAnimator.ofFloat(binding.viewGlow, "alpha", 0.75f, 1f, 0.75f).apply {
            duration = 600
        }

        AnimatorSet().apply {
            playTogether(scaleX, scaleY, alpha)
            start()
        }
    }
}
