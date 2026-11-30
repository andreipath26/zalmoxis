package com.zalmoxis.app.service

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.zalmoxis.app.security.PromptInjectionDefense
import java.util.regex.Pattern

/**
 * Phase 2.5: Android Notification Listener Service
 * Reads and summarizes user-approved notifications locally.
 *
 * Security Invariants:
 * 1. Requires explicit user consent via Android Notification Access settings.
 * 2. Filters out sensitive 2FA / OTP codes automatically.
 * 3. Scans all notification content through PromptInjectionDefense (Pipelock).
 * 4. Zero data exfiltration to the cloud.
 */
class ZalmoxisNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return

        // Ignore system noise and own notifications
        if (pkg == packageName || pkg.startsWith("com.android.systemui")) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        if (title.isBlank() && text.isBlank()) return

        // Filter out sensitive one-time verification passwords (OTPs)
        if (containsOtpOrSensitiveCode("$title $text")) {
            return
        }

        // Scan through PromptInjectionDefense before processing
        val scan = PromptInjectionDefense.scanAndEncapsulate("$title: $text", "android_notification")
        if (!scan.isSafe) {
            // Adversarial notification dropped
            return
        }

        // Store or summarize filtered notification in local queue
        onNotificationReceived(pkg, title, text)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // Notification dismissed by user
    }

    companion object {
        private val OTP_PATTERN = Pattern.compile(
            "\\b(?:code|otp|verification|pin|passcode|token|password)\\b.*\\b[0-9]{4,8}\\b",
            Pattern.CASE_INSENSITIVE
        )

        fun containsOtpOrSensitiveCode(text: String): Boolean {
            return OTP_PATTERN.matcher(text).find()
        }

        private var lastNotificationCallback: ((String, String, String) -> Unit)? = null

        fun setNotificationCallback(callback: (String, String, String) -> Unit) {
            lastNotificationCallback = callback
        }

        private fun onNotificationReceived(pkg: String, title: String, text: String) {
            lastNotificationCallback?.invoke(pkg, title, text)
        }
    }
}
