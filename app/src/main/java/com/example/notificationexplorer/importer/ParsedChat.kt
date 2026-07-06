package com.example.notificationexplorer.importer

data class ParsedMessage(
    val sender: String,
    val text: String?,
    val timestamp: Long,
    // Original filename referenced by the export (e.g. "00001-PHOTO.jpg")
    val attachmentOriginalName: String? = null,
    // Absolute path where we actually saved the media, if it was present in
    // a "with media" .zip export. Null for text-only exports/placeholders.
    val attachmentSavedPath: String? = null,
    val messageType: String = "TEXT"
)

data class ParsedChat(
    val suggestedTitle: String,
    val messages: List<ParsedMessage>,
    val participants: List<String>
)
