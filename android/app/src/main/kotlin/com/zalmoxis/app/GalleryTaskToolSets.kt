/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0.
 * Adapted from Google AI Edge Gallery MobileActionsTools.
 */
package com.zalmoxis.app

import com.google.ai.edge.litertlm.Tool
import com.google.ai.edge.litertlm.ToolParam
import com.google.ai.edge.litertlm.ToolSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class GalleryMobileActionRequest(
    val action: String,
    val fields: Map<String, String> = emptyMap(),
)

internal object GalleryTaskEventStore {
    private val _mobileAction = MutableStateFlow<GalleryMobileActionRequest?>(null)
    val mobileAction = _mobileAction.asStateFlow()
    fun requestAction(request: GalleryMobileActionRequest) { _mobileAction.value = request }
    fun clearAction() { _mobileAction.value = null }
}

internal class GalleryMobileActionsToolSet : ToolSet {
    @Tool(description = "Turns the flashlight on")
    fun turnOnFlashlight(): Map<String, String> = action("turnOnFlashlight")

    @Tool(description = "Turns the flashlight off")
    fun turnOffFlashlight(): Map<String, String> = action("turnOffFlashlight")

    @Tool(description = "Creates a contact in the phone's contact list.")
    fun createContact(
        @ToolParam(description = "The first name of the contact.") firstName: String,
        @ToolParam(description = "The last name of the contact.") lastName: String,
        @ToolParam(description = "The phone number of the contact.") phoneNumber: String,
        @ToolParam(description = "The email address of the contact.") email: String,
    ): Map<String, String> = action(
        "createContact",
        mapOf("firstName" to firstName, "lastName" to lastName, "phoneNumber" to phoneNumber, "email" to email),
    )

    @Tool(description = "Opens a prefilled email composer for the user to review and send.")
    fun sendEmail(
        @ToolParam(description = "The email address of the recipient.") to: String,
        @ToolParam(description = "The subject of the email.") subject: String,
        @ToolParam(description = "The body of the email.") body: String,
    ): Map<String, String> = action("sendEmail", mapOf("to" to to, "subject" to subject, "body" to body))

    @Tool(description = "Shows a location on a map.")
    fun showLocationOnMap(
        @ToolParam(description = "A place name, business, or address.") location: String,
    ): Map<String, String> = action("showLocationOnMap", mapOf("location" to location))

    @Tool(description = "Opens Wi-Fi settings.")
    fun openWifiSettings(): Map<String, String> = action("openWifiSettings")

    @Tool(description = "Opens a prefilled calendar event for the user to review and save.")
    fun createCalendarEvent(
        @ToolParam(description = "Date and time in YYYY-MM-DDTHH:MM:SS format.") datetime: String,
        @ToolParam(description = "The calendar event title.") title: String,
    ): Map<String, String> = action("createCalendarEvent", mapOf("datetime" to datetime, "title" to title))

    private fun action(name: String, fields: Map<String, String> = emptyMap()): Map<String, String> {
        GalleryTaskEventStore.requestAction(GalleryMobileActionRequest(name, fields))
        return mapOf("result" to "pending_user_confirmation", "action" to name)
    }
}


