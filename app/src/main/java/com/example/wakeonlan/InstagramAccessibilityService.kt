package com.example.wakeonlan

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * AccessibilityService that automatically fills the configured message and taps Send
 * inside Instagram Direct when armed by [InstagramAutoSender].
 */
class InstagramAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!InstagramAutoSender.isActive) return
        val pkg = event?.packageName?.toString() ?: return
        if (pkg != "com.instagram.android") return

        processWindow()
    }

    private fun processWindow() {
        if (!InstagramAutoSender.isActive) return
        val root = rootInActiveWindow ?: return

        try {
            when (InstagramAutoSender.stage) {
                InstagramAutoSender.Stage.WAITING_FOR_THREAD -> {
                    val composer = findComposerEditText(root)
                    if (composer != null) {
                        val args = Bundle().apply {
                            putCharSequence(
                                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                                InstagramAutoSender.messageToSend
                            )
                        }
                        composer.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                        val filled = composer.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                        if (filled) {
                            InstagramAutoSender.stage = InstagramAutoSender.Stage.TEXT_ENTERED
                            InstagramAutoSender.lastActionMillis = SystemClock.uptimeMillis()
                            // Schedule follow-up passes to tap the Send button once Instagram reveals it
                            mainHandler.postDelayed({ processWindow() }, 220L)
                            mainHandler.postDelayed({ processWindow() }, 500L)
                            mainHandler.postDelayed({ processWindow() }, 900L)
                        }
                        return
                    }

                    // If Instagram opened the user's profile first instead of the thread directly,
                    // tap the "Message" / "Zpráva" button once to enter the DM thread.
                    val now = SystemClock.uptimeMillis()
                    if (now - InstagramAutoSender.lastActionMillis > 1200L) {
                        val messageBtn = findProfileMessageButton(root)
                        if (messageBtn != null && clickNodeOrParent(messageBtn)) {
                            InstagramAutoSender.lastActionMillis = now
                        }
                    }
                }

                InstagramAutoSender.Stage.TEXT_ENTERED -> {
                    val sendBtn = findSendButton(root)
                    if (sendBtn != null && clickNodeOrParent(sendBtn)) {
                        InstagramAutoSender.clear()
                    }
                }

                InstagramAutoSender.Stage.IDLE -> Unit
            }
        } finally {
            // rootInActiveWindow does not require explicit recycle on modern APIs, safe no-op
        }
    }

    private fun findComposerEditText(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        // 1. Prefer Instagram's known DM composer resource IDs
        val knownIds = listOf(
            "com.instagram.android:id/row_thread_composer_edittext",
            "com.instagram.android:id/thread_composer_edittext"
        )
        for (id in knownIds) {
            val matches = root.findAccessibilityNodeInfosByViewId(id)
            val node = matches?.firstOrNull { it.isEditable && it.isVisibleToUser }
            if (node != null) return node
        }

        // 2. Fallback: traverse tree for any visible editable EditText
        return findNodeRecursive(root) { node ->
            node.isVisibleToUser &&
                (node.isEditable || node.className?.toString() == "android.widget.EditText") &&
                (node.viewIdResourceName?.contains("search", ignoreCase = true) != true)
        }
    }

    private fun findSendButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        // 1. Known Instagram DM Send button resource IDs
        val knownSendIds = listOf(
            "com.instagram.android:id/row_thread_composer_button_send",
            "com.instagram.android:id/row_thread_composer_send_button_container",
            "com.instagram.android:id/row_thread_composer_send_button_icon",
            "com.instagram.android:id/direct_send_button"
        )
        for (id in knownSendIds) {
            val matches = root.findAccessibilityNodeInfosByViewId(id)
            val node = matches?.firstOrNull { it.isVisibleToUser }
            if (node != null) return node
        }

        // 2. Match by viewId substring or localized Send labels ("Send", "Odeslat")
        val sendLabels = setOf("send", "odeslat", "send message", "odeslat zprávu")
        return findNodeRecursive(root) { node ->
            if (!node.isVisibleToUser) return@findNodeRecursive false
            val idName = node.viewIdResourceName?.lowercase().orEmpty()
            if (idName.contains("button_send") || idName.contains("send_button")) {
                return@findNodeRecursive true
            }
            val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            (text in sendLabels || desc in sendLabels) && !node.isEditable
        }
    }

    private fun findProfileMessageButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val labels = setOf("message", "zpráva", "poslat zprávu")
        return findNodeRecursive(root) { node ->
            if (!node.isVisibleToUser || node.isEditable) return@findNodeRecursive false
            val text = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            text in labels || desc in labels
        }
    }

    private fun findNodeRecursive(
        node: AccessibilityNodeInfo?,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (node == null) return null
        if (predicate(node)) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNodeRecursive(child, predicate)
            if (found != null) return found
        }
        return null
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 5) {
            if (cur.isClickable && cur.isEnabled) {
                return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            cur = cur.parent
            depth++
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    override fun onInterrupt() {
        InstagramAutoSender.clear()
    }
}
