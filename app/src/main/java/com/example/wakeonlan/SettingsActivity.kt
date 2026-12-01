package com.example.wakeonlan

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.example.wakeonlan.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: SharedPreferences
    private var isInstagramMode: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE)

        MainActivity.applyGoldGradient(binding.tvSettingsTitle)

        // Load existing config
        loadConfig()
        setupModeToggle()
        setupPresetChips()

        // Accessibility status shortcut
        binding.rowAccessibilityStatus.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: Exception) {
            }
        }

        // Back button
        binding.btnBack.setOnClickListener {
            finish()
        }

        // Save button
        binding.btnSave.setOnClickListener {
            saveConfig()
        }
    }

    override fun onResume() {
        super.onResume()
        updateAccessibilityStatusRow()
    }

    private fun loadConfig() {
        isInstagramMode = prefs.getBoolean(MainActivity.KEY_IG_MODE, false)
        binding.etDeviceName.setText(prefs.getString(MainActivity.KEY_DEVICE_NAME, ""))
        binding.etMac.setText(prefs.getString(MainActivity.KEY_MAC, ""))
        binding.etIp.setText(prefs.getString(MainActivity.KEY_IP, ""))

        val port = prefs.getInt(MainActivity.KEY_PORT, 9)
        binding.etPort.setText(port.toString())

        binding.etIgUsername.setText(prefs.getString(MainActivity.KEY_IG_USERNAME, ""))
        binding.etIgMessage.setText(prefs.getString(MainActivity.KEY_IG_MESSAGE, ""))
    }

    private fun setupModeToggle() {
        fun applyModeUi() {
            // FastPush SettingsToggleRow style
            binding.rowToggleIgMode.setBackgroundResource(
                if (isInstagramMode) R.drawable.bg_toggle_row_on else R.drawable.bg_toggle_row_off
            )
            binding.tvToggleIgLabel.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (isInstagramMode) R.color.onBackground else R.color.onSurfaceVariant
                )
            )
            binding.tvToggleIgState.text = if (isInstagramMode) "ON" else "OFF"
            binding.tvToggleIgState.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (isInstagramMode) R.color.goldMain else R.color.textDim
                )
            )

            // Segmented mode pills
            styleChip(binding.btnModeWol, !isInstagramMode)
            styleChip(binding.btnModeIg, isInstagramMode)

            // Toggle visible configuration section
            binding.layoutWolSection.visibility = if (isInstagramMode) View.GONE else View.VISIBLE
            binding.layoutInstagramSection.visibility = if (isInstagramMode) View.VISIBLE else View.GONE
        }

        binding.rowToggleIgMode.setOnClickListener {
            isInstagramMode = !isInstagramMode
            applyModeUi()
        }
        binding.btnModeWol.setOnClickListener {
            if (isInstagramMode) {
                isInstagramMode = false
                applyModeUi()
            }
        }
        binding.btnModeIg.setOnClickListener {
            if (!isInstagramMode) {
                isInstagramMode = true
                applyModeUi()
            }
        }

        applyModeUi()
    }

    private fun updateAccessibilityStatusRow() {
        val enabled = InstagramAutoSender.isAccessibilityServiceEnabled(this)
        binding.rowAccessibilityStatus.setBackgroundResource(
            if (enabled) R.drawable.bg_toggle_row_on else R.drawable.bg_toggle_row_off
        )
        binding.viewAccDot.setBackgroundResource(
            if (enabled) R.drawable.bg_status_dot_ready else R.drawable.bg_status_dot_dim
        )
        binding.tvAccSubtitle.text = getString(
            if (enabled) R.string.ig_accessibility_sub_on else R.string.ig_accessibility_sub_off
        )
        binding.tvAccActionBadge.text = if (enabled) "ACTIVE" else "ENABLE"
        binding.tvAccActionBadge.setTextColor(
            ContextCompat.getColor(this, if (enabled) R.color.goldMain else R.color.goldLight)
        )
    }

    private fun setupPresetChips() {
        val ipChips = listOf(
            binding.chipIp1 to "192.168.1.255",
            binding.chipIp0 to "192.168.0.255",
            binding.chipIpGlobal to "255.255.255.255"
        )
        val portChips = listOf(
            binding.chipPort9 to "9",
            binding.chipPort7 to "7"
        )
        val msgChips = listOf(
            binding.chipMsgWake to "Turn on my PC please!",
            binding.chipMsgHopOn to "Hop on PC!",
            binding.chipMsgPing to "Wake up ⚡"
        )

        fun updateChipStates() {
            val curIp = binding.etIp.text?.toString()?.trim().orEmpty()
            ipChips.forEach { (chip, ip) ->
                styleChip(chip, curIp == ip)
            }
            val curPort = binding.etPort.text?.toString()?.trim().orEmpty()
            portChips.forEach { (chip, p) ->
                styleChip(chip, curPort == p)
            }
            val curMsg = binding.etIgMessage.text?.toString()?.trim().orEmpty()
            msgChips.forEach { (chip, m) ->
                styleChip(chip, curMsg == m)
            }
        }

        ipChips.forEach { (chip, ip) ->
            chip.setOnClickListener {
                binding.etIp.setText(ip)
                binding.etIp.setSelection(ip.length)
                updateChipStates()
            }
        }

        portChips.forEach { (chip, p) ->
            chip.setOnClickListener {
                binding.etPort.setText(p)
                binding.etPort.setSelection(p.length)
                updateChipStates()
            }
        }

        msgChips.forEach { (chip, m) ->
            chip.setOnClickListener {
                binding.etIgMessage.setText(m)
                binding.etIgMessage.setSelection(m.length)
                updateChipStates()
            }
        }

        binding.etIp.doAfterTextChanged { updateChipStates() }
        binding.etPort.doAfterTextChanged { updateChipStates() }
        binding.etIgMessage.doAfterTextChanged { updateChipStates() }
        updateChipStates()
    }

    private fun styleChip(chip: TextView, active: Boolean) {
        chip.setBackgroundResource(
            if (active) R.drawable.bg_pill_chip_active else R.drawable.bg_pill_chip
        )
        chip.setTextColor(
            ContextCompat.getColor(
                this,
                if (active) R.color.goldLight else R.color.onSurfaceVariant
            )
        )
    }

    private fun saveConfig() {
        val deviceName = binding.etDeviceName.text.toString().trim()
        val mac = binding.etMac.text.toString().trim()
        val ip = binding.etIp.text.toString().trim()
        val portStr = binding.etPort.text.toString().trim()
        val igUserRaw = binding.etIgUsername.text.toString().trim()
        val igUsername = InstagramAutoSender.normalizeUsername(igUserRaw)
        val igMessage = binding.etIgMessage.text.toString().trim()

        binding.tilMac.error = null
        binding.tilIp.error = null
        binding.tilPort.error = null
        binding.tilIgUsername.error = null
        binding.tilIgMessage.error = null

        if (isInstagramMode) {
            if (igUsername.isEmpty()) {
                binding.tilIgUsername.error = getString(R.string.ig_invalid_username)
                return
            }
            if (igMessage.isEmpty()) {
                binding.tilIgMessage.error = getString(R.string.ig_invalid_message)
                return
            }
        } else {
            // Validate MAC
            if (mac.isNotEmpty() && !WakeOnLan.isValidMac(mac)) {
                binding.tilMac.error = getString(R.string.invalid_mac)
                return
            }

            // Validate IP
            if (ip.isNotEmpty() && !WakeOnLan.isValidIp(ip)) {
                binding.tilIp.error = getString(R.string.invalid_ip)
                return
            }

            // Validate Port
            if (portStr.isNotBlank() && !WakeOnLan.isValidPort(portStr)) {
                binding.tilPort.error = getString(R.string.invalid_port)
                return
            }
        }

        val port: Int = portStr.toIntOrNull()?.takeIf { it in 1..65535 } ?: 9

        // Save both WoL and Instagram configs to SharedPreferences so switching modes preserves both
        prefs.edit().apply {
            putBoolean(MainActivity.KEY_IG_MODE, isInstagramMode)
            putString(MainActivity.KEY_DEVICE_NAME, deviceName)
            putString(MainActivity.KEY_MAC, mac)
            putString(MainActivity.KEY_IP, ip)
            putInt(MainActivity.KEY_PORT, port)
            putString(MainActivity.KEY_IG_USERNAME, igUsername)
            putString(MainActivity.KEY_IG_MESSAGE, igMessage)
            apply()
        }

        Toast.makeText(this, getString(R.string.settings_saved), Toast.LENGTH_SHORT).show()
        finish()
    }
}
