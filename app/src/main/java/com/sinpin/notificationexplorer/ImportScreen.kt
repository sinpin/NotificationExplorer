package com.sinpin.notificationexplorer

import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.sinpin.notificationexplorer.db.AppDatabase
import com.sinpin.notificationexplorer.db.MessageEntity
import com.sinpin.notificationexplorer.importer.ChatExportParser
import com.sinpin.notificationexplorer.importer.ParsedChat
import com.sinpin.notificationexplorer.ui.WAGreen
import com.sinpin.notificationexplorer.ui.WATeal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(onDone: () -> Unit) {
    val context  = LocalContext.current
    val scope    = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var parsed        by remember { mutableStateOf<ParsedChat?>(null) }
    var pickedName    by remember { mutableStateOf<String?>(null) }
    var titleField    by remember { mutableStateOf("") }
    var meSelection   by remember { mutableStateOf<String?>(null) }
    var isLoading     by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var importProgress by remember { mutableStateOf(0f) }
    var selectedPlatform by remember { mutableStateOf("com.whatsapp") }
    
    val platforms = listOf(
        "com.whatsapp" to "WhatsApp",
        "org.telegram.messenger" to "Telegram",
        "org.telegram.messenger.web" to "Telegram",
        "org.telegram.plus" to "Telegram",
        "org.thunderdog.challegram" to "Telegram",
        "com.microsoft.teams" to "MS Teams",
        "com.sinpin.other" to "Other Format"
    )

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            Log.w("ImportScreen", "File selection cancelled")
            return@rememberLauncherForActivityResult
        }
        Log.i("ImportScreen", "File selected: $uri")
        isLoading  = true
        resultMessage = null
        val fileName = queryDisplayName(context, uri)
        Log.i("ImportScreen", "File name: $fileName")
        pickedName = fileName
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                Log.i("ImportScreen", "Starting ChatExportParser.parse()")
                ChatExportParser.parse(context, uri, fileName)
            }
            Log.i("ImportScreen", "ChatExportParser.parse() returned ${result.messages.size} messages")
            parsed     = result
            titleField = result.suggestedTitle
            meSelection = null
            isLoading  = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Import chat backup", color = Color.White) },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WATeal)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            // ── Limitations card ──────────────────────────────────────────────
            LimitationCard()

            // ── Instructions card ─────────────────────────────────────────────
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        Spacer(Modifier.size(8.dp))
                        Text("How to export from WhatsApp",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                    Text(
                        "1. Open WhatsApp\n" +
                        "2. Tap a chat → tap the contact/group name\n" +
                        "3. Scroll down → Export chat\n" +
                        "4. Choose \"Include media\" (for photos, voice notes, etc.)\n" +
                        "5. Share/save the .zip or .txt file\n" +
                        "6. Then tap the button below to import it here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            // ── Step 1 — Pick file ────────────────────────────────────────────
            Button(
                onClick = {
                    launcher.launch(
                        arrayOf("text/plain", "application/zip", "application/octet-stream", "*/*")
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = WATeal),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Choose exported .txt / .zip file")
            }

            if (pickedName != null) {
                Text(
                    "📄 $pickedName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // ── Step 2 — Configure ────────────────────────────────────────────
            val cur = parsed
            AnimatedVisibility(visible = cur != null && !isLoading, enter = fadeIn(), exit = fadeOut()) {
                if (cur != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HorizontalDivider()

                        Text(
                            "Found ${cur.messages.size} messages",
                            fontWeight = FontWeight.SemiBold,
                            color = WAGreen
                        )

                        OutlinedTextField(
                            value = titleField,
                            onValueChange = { titleField = it },
                            label = { Text("Chat name (editable)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Text("Select Source Platform", style = MaterialTheme.typography.bodyMedium)
                        // Wrapping chips in a flow row is ideal, but for simplicity we can use a Row with horizontal scroll or a grid.
                        // We will just use a Row with scroll.
                        androidx.compose.foundation.layout.Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            platforms.forEach { (pkg, label) ->
                                FilterChip(
                                    selected = selectedPlatform == pkg,
                                    onClick = { selectedPlatform = pkg },
                                    label = { Text(label) }
                                )
                            }
                        }

                        if (cur.participants.isNotEmpty()) {
                            Text("Which participant is you?",
                                style = MaterialTheme.typography.bodyMedium)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                cur.participants.forEach { name ->
                                    FilterChip(
                                        selected = meSelection == name,
                                        onClick  = { meSelection = name },
                                        label    = { Text(name, maxLines = 1) }
                                    )
                                }
                            }
                            Text(
                                "Selecting yourself correctly flips outgoing message alignment.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // ── Step 3 — Import ───────────────────────────────────
                        Button(
                            onClick = {
                                isLoading = true
                                scope.launch {
                                    val count = withContext(Dispatchers.IO) {
                                        saveImportedChat(
                                            context, cur, titleField.trim().ifBlank { "Imported chat" }, meSelection, selectedPlatform

                                        )
                                    }
                                    resultMessage = "✅ Imported $count message(s) into \"$titleField\"."
                                    isLoading = false
                                }
                            },
                            enabled = !isLoading && titleField.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = WAGreen),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Save to local backup")
                            }
                        }
                    }
                }
            }

            // ── Result ────────────────────────────────────────────────────────
            val result = resultMessage
            if (result != null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null,
                            tint = WAGreen, modifier = Modifier.size(32.dp))
                        Column {
                            Text(result, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                                Text("View chats")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LimitationCard() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        )
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null,
                    tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.size(8.dp))
                Text("Platform limitations",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer)
            }
            Text(
                "• WhatsApp's internal database (msgstore.db) is encrypted and cannot " +
                "be accessed without root — this import uses WhatsApp's own export feature.\n" +
                "• Exports are capped at ~40,000 messages per chat by WhatsApp.\n" +
                "• A text-only export replaces attachments with placeholder text like " +
                "\"image omitted\". Choose \"Include media\" for actual files.\n" +
                "• Live notification capture (always running) has no such limits.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

// ── Helpers ───────────────────────────────────────────────────────────────────

private suspend fun saveImportedChat(
    context: android.content.Context,
    parsed: ParsedChat,
    title: String,
    meName: String?,
    selectedPlatform: String
): Int {
    Log.i("ImportScreen", "saveImportedChat called: title=$title, messages=${parsed.messages.size}, meName=$meName")
    val db = AppDatabase.getInstance(context)
    val deviceId = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "unknown"
    val entities = parsed.messages.map { m ->
        val dedupeKey = "$deviceId|import|$title|${m.sender}|${m.text ?: ""}|${m.timestamp}"
        MessageEntity(
            packageName    = selectedPlatform,
            appVariant     = "IMPORT",
            conversationTitle = title,
            sender         = m.sender,
            messageText    = m.text,
            messageType    = m.messageType,
            mediaPath      = m.attachmentSavedPath,
            timestamp      = m.timestamp,
            notificationKey = null,
            postTime       = m.timestamp,
            dedupeKey      = dedupeKey,
            isFromMe       = meName != null && m.sender == meName,
            deviceId       = deviceId
        )
    }
    Log.i("ImportScreen", "Created ${entities.size} MessageEntity objects")
    db.messageDao().insertAll(entities)
    Log.i("ImportScreen", "insertAll completed, returning ${entities.size}")
    return entities.size
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String? {
    var name: String? = null
    val cursor: Cursor? = context.contentResolver.query(uri, null, null, null, null)
    cursor?.use {
        if (it.moveToFirst()) {
            val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) name = it.getString(idx)
        }
    }
    return name
}
