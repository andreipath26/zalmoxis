package com.zalmoxis.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Executes Gallery MobileActions only after the user confirms the displayed preview. */
internal object GalleryMobileActionExecutor {
    fun preview(action: GalleryMobileActionRequest): String = when (action.action) {
        "turnOnFlashlight" -> "Turn on this device's flashlight."
        "turnOffFlashlight" -> "Turn off this device's flashlight."
        "createContact" -> "Open Contacts with this new contact:\\n" +
            listOf(action.fields["firstName"], action.fields["lastName"]).filterNotNull().joinToString(" ") +
            "\\nPhone: ${action.fields["phoneNumber"].orEmpty()}\\nEmail: ${action.fields["email"].orEmpty()}"
        "sendEmail" -> "Open an email draft to ${action.fields["to"].orEmpty()} with the model's subject and message. You can review it before sending."
        "showLocationOnMap" -> "Open Maps to search for ${action.fields["location"].orEmpty()}."
        "openWifiSettings" -> "Open Android Wi-Fi settings."
        "createCalendarEvent" -> "Open Calendar with the event: ${action.fields["title"].orEmpty()} at ${action.fields["datetime"].orEmpty()}. Review it before saving."
        else -> "Run the requested Android action."
    }

    fun needsCameraPermission(action: GalleryMobileActionRequest): Boolean =
        action.action == "turnOnFlashlight" || action.action == "turnOffFlashlight"

    fun execute(context: Context, action: GalleryMobileActionRequest) {
        when (action.action) {
            "turnOnFlashlight" -> setFlashlight(context, true)
            "turnOffFlashlight" -> setFlashlight(context, false)
            "createContact" -> {
                val first = field(action, "firstName", 80)
                val last = field(action, "lastName", 80)
                val phone = field(action, "phoneNumber", 40)
                val email = field(action, "email", 254)
                val intent = Intent(Intent.ACTION_INSERT).setType(ContactsContract.Contacts.CONTENT_TYPE)
                    .putExtra(ContactsContract.Intents.Insert.NAME, listOf(first, last).filter(String::isNotBlank).joinToString(" "))
                if (phone.isNotBlank()) intent.putExtra(ContactsContract.Intents.Insert.PHONE, phone)
                if (email.isNotBlank()) intent.putExtra(ContactsContract.Intents.Insert.EMAIL, email)
                launch(context, intent)
            }
            "sendEmail" -> {
                val to = field(action, "to", 254)
                require(android.util.Patterns.EMAIL_ADDRESS.matcher(to).matches()) { "The email recipient is invalid." }
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(to)}"))
                    .putExtra(Intent.EXTRA_SUBJECT, field(action, "subject", 200))
                    .putExtra(Intent.EXTRA_TEXT, field(action, "body", 8_000))
                launch(context, intent)
            }
            "showLocationOnMap" -> {
                val place = field(action, "location", 200)
                require(place.isNotBlank()) { "Enter a place or address." }
                launch(context, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(place)}")))
            }
            "openWifiSettings" -> {
                val intent = if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_WIFI)
                    else Intent(Settings.ACTION_WIFI_SETTINGS)
                launch(context, intent)
            }
            "createCalendarEvent" -> {
                val datetime = LocalDateTime.parse(
                    field(action, "datetime", 40),
                    DateTimeFormatter.ISO_LOCAL_DATE_TIME,
                ).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.Events.TITLE, field(action, "title", 200))
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, datetime)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, datetime + 60 * 60 * 1000)
                launch(context, intent)
            }
            else -> error("Unknown Gallery device action.")
        }
    }

    private fun setFlashlight(context: Context, enabled: Boolean) {
        check(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            "Camera permission is needed to control the flashlight."
        }
        val cameraManager = context.getSystemService(CameraManager::class.java)
        val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: error("This device does not report a controllable flashlight.")
        cameraManager.setTorchMode(cameraId, enabled)
    }

    private fun field(action: GalleryMobileActionRequest, name: String, max: Int): String =
        action.fields[name].orEmpty().trim().also {
            require(it.length <= max) { "The requested $name field is too long." }
        }

    private fun launch(context: Context, intent: Intent) {
        require(intent.resolveActivity(context.packageManager) != null) {
            "No Android app is available to complete this action."
        }
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
