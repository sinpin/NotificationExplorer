package com.sinpin.notificationexplorer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import android.widget.Toast
import android.provider.Settings
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.sinpin.notificationexplorer.db.AppDatabase
import com.sinpin.notificationexplorer.db.MessageEntity
import com.sinpin.notificationexplorer.ui.AvatarCircle
import com.sinpin.notificationexplorer.ui.DeletedColor
import com.sinpin.notificationexplorer.ui.IncomingBubble
import com.sinpin.notificationexplorer.ui.IncomingBubbleDark
import com.sinpin.notificationexplorer.ui.MediaPlayerBar
import com.sinpin.notificationexplorer.ui.OutgoingBubble
import com.sinpin.notificationexplorer.ui.OutgoingBubbleDark
import com.sinpin.notificationexplorer.ui.WAGreen
import com.sinpin.notificationexplorer.ui.WATeal
import com.sinpin.notificationexplorer.ui.WallpaperDark
import com.sinpin.notificationexplorer.ui.WallpaperLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ── Display item model ────────────────────────────────────────────────────────

private sealed class ChatItem {
    data class DateHeader(val label: String, val dateKey: String) : ChatItem()
    data class Msg(val entity: MessageEntity) : ChatItem()
    object UnreadHeader : ChatItem()
}

private fun buildDisplayList(messages: List<MessageEntity>): List<ChatItem> {
    android.util.Log.d("ChatDetail", "Building display list for ${messages.size} messages")
    val result = mutableListOf<ChatItem>()
    val keyFmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
    var lastKey = ""
    var unreadHeaderInserted = false

    try {
        for (msg in messages) {
            val key = try {
                keyFmt.format(Date(msg.postTime))
            } catch (e: Exception) {
                android.util.Log.e("ChatDetail", "Error formatting date for msg id: ${msg.id}, postTime: ${msg.postTime}", e)
                "unknown_date"
            }

            if (key != lastKey) {
                result += ChatItem.DateHeader(formatDateLabel(msg.postTime), key)
                lastKey = key
            }

            if (!msg.isReadMessage && !msg.isFromMe && !unreadHeaderInserted) {
                result += ChatItem.UnreadHeader
                unreadHeaderInserted = true
            }

            result += ChatItem.Msg(msg)
        }
    } catch (e: Exception) {
        android.util.Log.e("ChatDetail", "Fatal error in buildDisplayList", e)
    }
    return result
}

private fun formatDateLabel(timestamp: Long): String {
    val calendar = Calendar.getInstance().apply { timeInMillis = timestamp }
    val now = Calendar.getInstance()

    return when {
        sameDay(calendar, now) -> "TODAY"
        sameDay(calendar, Calendar.getInstance().apply { add(Calendar.DATE, -1) }) -> "YESTERDAY"
        else -> SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
    }
}

private fun sameDay(c1: Calendar, c2: Calendar): Boolean {
    return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
           c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(title: String, packageName: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()
    
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showMembersDialog by remember { mutableStateOf(false) }
    val filterParticipants = remember { mutableStateListOf<String>() }
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }

    val clipboardManager = LocalClipboardManager.current

    // Message to show detail dialog for (avatar click)
    var viewingMessageDetail by remember { mutableStateOf<MessageEntity?>(null) }
    // Message awaiting delete confirmation
    var messageToDelete by remember { mutableStateOf<MessageEntity?>(null) }
    // Message to show reaction details for
    var reactionDialogMessage by remember { mutableStateOf<MessageEntity?>(null) }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Thread") },
            text = { Text("Are you sure you want to delete the entire conversation with '$title' permanently?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            db.messageDao().deleteConversation(title, packageName)
                            onBack()
                        }
                    }
                ) { Text("Delete", color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear Messages") },
            text = { Text("Are you sure you want to clear all messages in this thread?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            db.messageDao().clearConversation(title, packageName)
                            val now = System.currentTimeMillis()
                            val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
                            db.messageDao().insert(MessageEntity(
                                packageName = packageName,
                                conversationTitle = title,
                                sender = null,
                                messageText = "Messages cleared",
                                messageType = "SYSTEM",
                                mediaPath = null,
                                timestamp = now,
                                notificationKey = null,
                                postTime = now,
                                dedupeKey = "$deviceId|CLEAR_${title}_$now",
                                isReadMessage = true,
                                deviceId = deviceId
                            ))
                            showClearDialog = false
                        }
                    }
                ) { Text("Clear", color = Color.Red) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }

    val allMessages by remember(title, packageName, searchQuery) {
        android.util.Log.d("ChatDetail", "Fetching messages for: $title [$packageName] query='$searchQuery'")
        if (searchQuery.isBlank()) {
            db.messageDao().getMessagesForConversation(title, packageName)
        } else {
            db.messageDao().searchInConversation(title, packageName, searchQuery)
        }
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val participants by remember(title, packageName) { db.messageDao().getParticipants(title, packageName) }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val allParticipants = remember(participants) {
        participants.sorted()
    }

    val filteredMessages = remember(allMessages, filterParticipants.toList()) {
        if (filterParticipants.isEmpty()) allMessages
        else allMessages.filter { 
            filterParticipants.contains(it.sender) || (it.isFromMe && filterParticipants.contains("Me"))
        }
    }

    val isGroup = remember(participants) { participants.size > 1 }
    val displayItems = remember(filteredMessages) { buildDisplayList(filteredMessages) }
    val listState = rememberLazyListState()

    val chatMetadata by remember(title) { db.messageDao().getChatMetadata(title) }
        .collectAsStateWithLifecycle(initialValue = null)

    // Fullscreen image viewer state
    var viewingImagePath by remember { mutableStateOf<String?>(null) }
    var viewingParticipant by remember { mutableStateOf<String?>(null) }
    var participantPhone by remember { mutableStateOf<String?>(null) }

    // Mark as read after a short delay when entering or receiving new messages
    LaunchedEffect(title, packageName, allMessages.size) {
        val hasUnread = allMessages.any { !it.isReadMessage }
        if (hasUnread) {
            delay(1500) // Keep them "distinguishable" for a moment
            db.messageDao().markAsRead(title, packageName)
        }
        val hasUnreadCall = allMessages.any { it.messageType.startsWith("CALL_") && !it.isReadCall }
        if (hasUnreadCall) {
            db.messageDao().markCallAsRead(title, packageName)
        }
    }

    // Auto-scroll to first unread message when entering
    LaunchedEffect(title) {
        val unreadIndex = displayItems.indexOfFirst { it is ChatItem.UnreadHeader }
        if (unreadIndex != -1) {
            listState.scrollToItem(unreadIndex)
        } else if (displayItems.isNotEmpty() && searchQuery.isBlank() && filterParticipants.isEmpty()) {
            listState.scrollToItem(displayItems.size - 1)
        }
    }

    // Auto-scroll to bottom only when new messages arrive *after* we are already at the bottom
    // or if it's the very first load and no unread.
    LaunchedEffect(displayItems.size) {
        if (displayItems.isNotEmpty() && searchQuery.isBlank() && filterParticipants.isEmpty()) {
            val isAtBottom = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index == listState.layoutInfo.totalItemsCount - 2
            if (isAtBottom || listState.firstVisibleItemIndex == 0) {
                listState.animateScrollToItem(displayItems.size - 1)
            }
        }
    }

    val isDark = isSystemInDarkTheme()
    val wallpaper = if (isDark) WallpaperDark else WallpaperLight

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { showMembersDialog = true }
                        ) {
                            AvatarCircle(name = title, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        maxLines = 2
                                    )
                                    if (filterParticipants.isNotEmpty()) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Default.FilterList,
                                            contentDescription = "Filtered",
                                            tint = Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                if (allMessages.isNotEmpty()) {
                                    Text(
                                        text = when {
                                            filterParticipants.isNotEmpty() -> "Showing ${filterParticipants.size} selected"
                                            isGroup -> "${participants.size} members"
                                            else -> "Tap for info"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            when {
                                searchActive -> { searchActive = false; searchQuery = "" }
                                filterParticipants.isNotEmpty() -> filterParticipants.clear()
                                else -> onBack()
                            }
                        }) {
                            Icon(
                                if (searchActive || filterParticipants.isNotEmpty()) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                    },
                    actions = {
                        if (!searchActive) {
                            IconButton(onClick = { searchActive = true }) {
                                Icon(Icons.Default.Search, "Search chat", tint = Color.White)
                            }
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(Icons.Default.MoreVert, "More options", tint = Color.White)
                                }
                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Export as TXT") },
                                        onClick = {
                                            showMenu = false
                                            ExportUtils.exportChatAsTxt(context, title, allMessages)
                                        },
                                        leadingIcon = { Icon(Icons.Default.Article, null) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export as JSON") },
                                        onClick = {
                                            showMenu = false
                                            ExportUtils.exportChatAsJson(context, title, allMessages)
                                        },
                                        leadingIcon = { Icon(Icons.Default.Share, null) }
                                    )
                                    androidx.compose.material3.HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Clear Messages") },
                                        onClick = {
                                            showMenu = false
                                            showClearDialog = true
                                        },
                                        leadingIcon = { Icon(Icons.Default.DeleteSweep, null) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete Thread") },
                                        onClick = {
                                            showMenu = false
                                            showDeleteDialog = true
                                        },
                                        leadingIcon = { Icon(Icons.Default.Delete, null, tint = Color.Red) }
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    ),
                    modifier = Modifier.background(
                        brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                            colors = listOf(com.sinpin.notificationexplorer.ui.GradientStart, com.sinpin.notificationexplorer.ui.GradientEnd)
                        )
                    )
                )
                AnimatedVisibility(visible = searchActive) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search in this chat...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(WATeal)
                            .padding(8.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = Color.White,
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(24.dp)
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(wallpaper)
                .padding(padding)
        ) {
            if (filteredMessages.isEmpty() && allMessages.isNotEmpty()) {
                 // Searching or filtering returned no results
                 Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (filterParticipants.isNotEmpty()) "No messages from selected participants"
                        else "No results found for \"$searchQuery\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Gray,
                        textAlign = TextAlign.Center
                    )
                }
            } else if (allMessages.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No messages captured yet.\nMessages appear here as WhatsApp\nnotifications arrive.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    val seenKeys = mutableSetOf<String>()
                    items(
                        items = displayItems,
                        key = { item ->
                            val rawKey = when (item) {
                                is ChatItem.DateHeader -> "header_${item.dateKey}"
                                is ChatItem.UnreadHeader -> "unread_header"
                                is ChatItem.Msg       -> "msg_${item.entity.id}"
                            }
                            var finalKey = rawKey
                            var counter = 1
                            while (!seenKeys.add(finalKey)) {
                                finalKey = "${rawKey}_dup_$counter"
                                counter++
                            }
                            finalKey
                        }
                    ) { item ->
                        when (item) {
                            is ChatItem.DateHeader -> DateSeparator(item.label)
                            is ChatItem.UnreadHeader -> UnreadSeparator()
                            is ChatItem.Msg -> {
                                if (isSystemMessage(item.entity)) {
                                    SystemMessage(item.entity.messageText ?: "")
                                } else {
                                    MessageBubble(
                                        msg = item.entity,
                                        showSenderLabel = isGroup && !item.entity.isFromMe && filterParticipants.isEmpty(),
                                        showAvatar = !item.entity.isFromMe,
                                        isDark = isDark,
                                        onImageClick = { path -> viewingImagePath = path },
                                        onAvatarClick = { _ ->
                                            viewingMessageDetail = item.entity
                                        },
                                        onReactionClick = { reactionDialogMessage = item.entity },
                                        onLongClick = {
                                            messageToDelete = item.entity
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-screen image viewer dialog
    val imgPath = viewingImagePath
    if (imgPath != null) {
        Dialog(
            onDismissRequest = { viewingImagePath = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { viewingImagePath = null },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = File(imgPath),
                    contentDescription = "Full-size image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    if (showMembersDialog) {
        MembersDialog(
            chatTitle = title,
            participants = allParticipants,
            currentFilters = filterParticipants,
            isGroup = isGroup,
            metadata = chatMetadata,
            onUpdateMetadata = { desc, admin ->
                scope.launch {
                    db.messageDao().insertChatMetadata(
                        com.sinpin.notificationexplorer.db.ChatMetadataEntity(
                            conversationTitle = title,
                            description = desc,
                            adminName = admin
                        )
                    )
                }
            },
            onToggleParticipant = { participant ->
                if (filterParticipants.contains(participant)) {
                    filterParticipants.remove(participant)
                } else {
                    filterParticipants.add(participant)
                }
            },
            onDismiss = { showMembersDialog = false }
        )
    }

    if (viewingParticipant != null) {
        ParticipantDetailDialog(
            name = viewingParticipant!!,
            phone = participantPhone,
            onDismiss = { viewingParticipant = null }
        )
    }

    // Message detail dialog (from avatar click)
    val msgDetail = viewingMessageDetail
    if (msgDetail != null) {
        MessageDetailDialog(
            msg = msgDetail,
            appPackageName = packageName,
            onDismiss = { viewingMessageDetail = null }
        )
    }

    // Single message delete confirmation
    val msgDel = messageToDelete
    if (msgDel != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { messageToDelete = null },
            title = { Text("Message Options") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            msgDel.messageText ?: "[${msgDel.messageType.lowercase()}]",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val copy = msgDel.messageText
                        if (!copy.isNullOrBlank()) {
                            clipboardManager.setText(AnnotatedString(copy))
                            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                        }
                        messageToDelete = null
                    }
                ) { Text("Copy") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        scope.launch { db.messageDao().deleteMessageById(msgDel.id) }
                        messageToDelete = null
                    }) { Text("Delete", color = Color.Red) }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { messageToDelete = null }) { Text("Cancel") }
                }
            }
        )
    }

    val reactionMsg = reactionDialogMessage
    if (reactionMsg != null) {
        ReactionSendersDialog(
            message = reactionMsg,
            allMessages = allMessages,
            onDismiss = { reactionDialogMessage = null }
        )
    }
}

private fun isSystemMessage(msg: MessageEntity): Boolean {
    val text = msg.messageText ?: ""
    return (msg.sender == null && !msg.isFromMe) || 
           text.contains("blocked", ignoreCase = true) || 
           text.contains("unblocked", ignoreCase = true) ||
           text.contains("changed their phone number", ignoreCase = true) ||
           text.contains("security code changed", ignoreCase = true) ||
           text.contains("Messages and calls are end-to-end encrypted", ignoreCase = true)
}

@Composable
private fun SystemMessage(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = Color.Black.copy(alpha = 0.08f),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                color = Color.DarkGray
            )
        }
    }
}

@Composable
fun MembersDialog(
    chatTitle: String,
    participants: List<String>,
    currentFilters: List<String>,
    isGroup: Boolean,
    metadata: com.sinpin.notificationexplorer.db.ChatMetadataEntity?,
    onUpdateMetadata: (String?, String?) -> Unit,
    onToggleParticipant: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var isEditing by remember { mutableStateOf(false) }
    var editDescription by remember(metadata) { mutableStateOf(metadata?.description ?: "") }
    var editAdmin by remember(metadata) { mutableStateOf(metadata?.adminName ?: "") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 6.dp,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    IconButton(
                        onClick = { isEditing = !isEditing },
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Icon(
                            if (isEditing) Icons.Default.Close else Icons.Default.Edit,
                            contentDescription = "Edit metadata",
                            tint = WATeal,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            if (isGroup) Icons.Default.Group else Icons.Default.Person,
                            contentDescription = null,
                            tint = WATeal,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = if (isGroup) "Group Details" else "Contact Details",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = chatTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                
                if (isGroup) {
                    Spacer(Modifier.height(8.dp))
                    if (isEditing) {
                        OutlinedTextField(
                            value = editAdmin,
                            onValueChange = { editAdmin = it },
                            label = { Text("Admin") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = editDescription,
                            onValueChange = { editDescription = it },
                            label = { Text("Description") },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 3
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                onUpdateMetadata(editDescription, editAdmin)
                                isEditing = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = WATeal)
                        ) {
                            Text("Save Changes")
                        }
                    } else {
                        Text(
                            text = "Admin: ${metadata?.adminName ?: "Unknown"}\nDescription: ${metadata?.description ?: "WhatsApp backup group chat."}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
                
                Text(
                    text = "Filter by Participant",
                    style = MaterialTheme.typography.labelLarge,
                    color = WATeal
                )

                Spacer(Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier.heightIn(max = 200.dp)
                ) {
                    items(participants) { participant ->
                        ParticipantItem(
                            name = participant,
                            isSelected = currentFilters.contains(participant),
                            onClick = { onToggleParticipant(participant) }
                        )
                    }
                }
                
                Spacer(Modifier.height(24.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Close",
                        modifier = Modifier
                            .clickable { onDismiss() }
                            .padding(8.dp),
                        color = WATeal,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ParticipantItem(name: String, isSelected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
        Checkbox(
            checked = isSelected,
            onCheckedChange = { onClick() },
            colors = CheckboxDefaults.colors(checkedColor = WATeal)
        )
        Spacer(Modifier.width(8.dp))
        AvatarCircle(name = name, size = 32.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (isSelected) WATeal else Color.Unspecified,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun DateSeparator(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = label,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun UnreadSeparator() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(WATeal.copy(alpha = 0.3f))
        )
        Surface(
            color = Color(0xFFE1F5FE),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, WATeal.copy(alpha = 0.5f))
        ) {
            Text(
                text = "UNCUT MESSAGES BELOW",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = WATeal
            )
        }
    }
}

/**
 * Detects "Reacted 👍 to \"some text\"" or standard SMS/iMessage reactions like "Loved “text”".
 * Returns a Pair of (emoji, quotedText?) if it's a reaction message, null otherwise.
 */
private fun parseReactionMessage(text: String?): Pair<String, String?>? {
    if (text.isNullOrBlank()) return null
    val t = text.trim()
    
    // 1. WhatsApp/Telegram style: "Reacted <emoji(s)> to "<quoted>"" or "Reacted <emoji(s)> to a message"
    val regexWaQuote = Regex("""^[Rr]eacted\s+(.+?)\s+to\s+["“](.+)["”]$""")
    val regexWaNoQuote = Regex("""^[Rr]eacted\s+(.+?)\s+to\s+(.+)$""")
    
    val m = regexWaQuote.find(t)
    if (m != null) {
        return m.groupValues[1].trim() to m.groupValues[2].trim()
    }
    val m2 = regexWaNoQuote.find(t)
    if (m2 != null) {
        val emoji = m2.groupValues[1].trim()
        val rest = m2.groupValues[2].trim()
        if (emoji.length <= 8 && emoji.any { it.code > 127 }) {
            return emoji to rest.takeIf { it != "a message" && it != "a photo" && it != "a video" && it != "a sticker" }
        }
    }
    
    // 2. iMessage/SMS fallback style: "Liked “Hi”", "Loved an image", etc.
    val smsRegex = Regex("""^(Liked|Loved|Disliked|Laughed at|Emphasized|Questioned)\s+(?:["“](.+)["”]|an? (.+))$""", RegexOption.IGNORE_CASE)
    val m3 = smsRegex.find(t)
    if (m3 != null) {
        val action = m3.groupValues[1].lowercase()
        val emoji = when (action) {
            "liked" -> "👍"
            "loved" -> "❤️"
            "disliked" -> "👎"
            "laughed at" -> "😂"
            "emphasized" -> "‼️"
            "questioned" -> "❓"
            else -> "👍"
        }
        val quote1 = m3.groupValues[2].trim()
        val quote2 = m3.groupValues[3].trim()
        val quote = if (quote1.isNotEmpty()) quote1 else if (quote2.isNotEmpty() && quote2 != "image" && quote2 != "message" && quote2 != "photo" && quote2 != "video") quote2 else null
        return emoji to quote
    }
    
    return null
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    msg: MessageEntity,
    showSenderLabel: Boolean,
    showAvatar: Boolean,
    isDark: Boolean,
    onImageClick: (String) -> Unit,
    onAvatarClick: (String) -> Unit,
    onReactionClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    // Detect "Reacted 👍 to \"some text\"" pattern — treat as our own message
    val reactionInfo = remember(msg.messageText) { parseReactionMessage(msg.messageText) }
    val isReactionMsg = reactionInfo != null
    val isMe = msg.isFromMe || isReactionMsg
    val isImportant = msg.messageType.contains("_IMPORTANT")
    val context = androidx.compose.ui.platform.LocalContext.current
    val importantBgHex = if (isImportant) {
        remember { com.sinpin.notificationexplorer.settings.SettingsManager.getImportantBgColor(context) }
    } else null
    val importantBgColor = importantBgHex?.let {
        try { Color(android.graphics.Color.parseColor(it)) } catch (e: Exception) { Color(0xFFFFF59D) }
    }
    val bubbleColor = when {
        isImportant -> importantBgColor ?: if (isDark) Color(0xFFF9A825) else Color(0xFFFFF59D)
        isMe  -> if (isDark) OutgoingBubbleDark else OutgoingBubble
        else  -> if (isDark) IncomingBubbleDark else IncomingBubble
    }
    val textColor = if (isImportant) Color(0xFF000000) else if (isDark) Color(0xFFE9EDE0) else Color(0xFF111B21)
    val isSticker = msg.messageType.uppercase() == "STICKER"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!isMe && showAvatar && !isSticker) {
            AvatarCircle(
                name = msg.sender ?: "Unknown",
                size = 30.dp,
                modifier = Modifier.clickable { onAvatarClick(msg.sender ?: "Unknown") }
            )
            Spacer(Modifier.width(8.dp))
        } else if (!isMe && !isSticker) {
            Spacer(Modifier.width(38.dp))
        }

        Column(horizontalAlignment = if (isMe) Alignment.End else Alignment.Start) {
            if (isSticker) {
                StickerContent(msg.mediaPath)
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        timeFmt.format(Date(msg.postTime)),
                        style = MaterialTheme.typography.labelSmall,
                        color = (if (isDark) Color.White else Color.Black).copy(alpha = 0.5f)
                    )
                }
            } else {
                Box {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = bubbleColor),
                        shape = RoundedCornerShape(
                            topStart = if (isMe) 12.dp else 4.dp,
                            topEnd = if (isMe) 4.dp else 12.dp,
                            bottomStart = 12.dp,
                            bottomEnd = 12.dp
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .widthIn(max = 280.dp)
                            .combinedClickable(
                                onClick = { /* Normal click */ },
                                onLongClick = onLongClick
                            )
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            if (showSenderLabel && msg.sender != null) {
                                Text(
                                    msg.sender,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = WATeal
                                )
                                Spacer(Modifier.height(2.dp))
                            }

                            if (msg.replyToSender != null || msg.replyToText != null) {
                                ReplyBubble(
                                    sender = msg.replyToSender,
                                    text = msg.replyToText,
                                    isDark = isDark
                                )
                                Spacer(Modifier.height(4.dp))
                            }

                            if (msg.deletionDetected) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Block,
                                        contentDescription = null,
                                        tint = DeletedColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        "This message was deleted",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontStyle = FontStyle.Italic,
                                        color = DeletedColor
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                            }

                            when {
                                isReactionMsg -> {
                                    // Show the quoted text the reaction was for (or a placeholder)
                                    val quotedText = reactionInfo!!.second
                                    if (!quotedText.isNullOrBlank()) {
                                        Text(
                                            quotedText,
                                            color = textColor.copy(alpha = 0.75f),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontStyle = FontStyle.Italic
                                        )
                                    } else {
                                        Text(
                                            reactionInfo.first, // just the emoji
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    }
                                }
                                msg.messageType.uppercase().startsWith("TEXT") -> {
                                    if (!msg.messageText.isNullOrBlank()) {
                                        Text(
                                            text = msg.messageText, 
                                            color = textColor,
                                            fontWeight = if (isImportant) FontWeight.Bold else null
                                        )
                                    }
                                }
                                msg.messageType.uppercase().startsWith("IMAGE") -> {
                                    ImageContent(msg.mediaPath, msg.messageText, textColor, onImageClick)
                                }
                                msg.messageType.uppercase().startsWith("VIDEO") -> {
                                    VideoContent(msg.mediaPath, textColor)
                                }
                                msg.messageType.uppercase().startsWith("AUDIO") -> {
                                    AudioContent(msg.mediaPath, msg.messageText, textColor)
                                }
                                msg.messageType.uppercase().startsWith("DOCUMENT") -> {
                                    DocumentContent(msg.mediaPath, msg.messageText, textColor)
                                }
                                msg.messageType.uppercase().startsWith("CALL_") -> {
                                    CallContent(msg.messageType, textColor)
                                }
                                else -> {
                                    val safeType = msg.messageType.lowercase().replace("_important", "")
                                    Text(
                                        "[$safeType]",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = textColor.copy(alpha = 0.7f)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    timeFmt.format(Date(msg.postTime)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textColor.copy(alpha = 0.55f)
                                )
                            }
                        }
                    }
                    
                    if (!msg.isReadMessage && !isMe) {
                        Surface(
                            modifier = Modifier
                                .size(8.dp)
                                .align(Alignment.TopEnd)
                                .offset(x = 4.dp, y = (-4).dp),
                            shape = CircleShape,
                            color = Color(0xFF25D366),
                            border = BorderStroke(1.dp, Color.White)
                        ) {}
                    }
                }
            }
            // Reaction badge: for reaction messages use the extracted emoji on bottom-right;
            // for normal messages use the stored reactions field.
            val badgeEmoji = when {
                isReactionMsg -> reactionInfo!!.first
                !msg.reactions.isNullOrBlank() -> msg.reactions
                else -> null
            }
            if (badgeEmoji != null) {
                ReactionBadge(reactions = badgeEmoji, isMe = isMe, onClick = onReactionClick)
            }
        }
        
        if (isMe) {
            Spacer(Modifier.width(4.dp))
        }
    }
}

@Composable
private fun CallContent(messageType: String, textColor: Color) {
    val isVideo = messageType.contains("VIDEO")
    val isMissed = messageType.contains("MISSED")
    val isIncoming = messageType.contains("INCOMING")
    val isOutgoing = messageType.contains("OUTGOING")
    val isBlocked = messageType.contains("BLOCKED") || messageType.contains("REJECTED")
    
    val icon = when {
        isBlocked -> Icons.Default.Block
        isVideo && isMissed -> Icons.AutoMirrored.Filled.CallMissed
        isVideo && isIncoming -> Icons.AutoMirrored.Filled.CallReceived
        isVideo && isOutgoing -> Icons.AutoMirrored.Filled.CallMade
        isVideo -> Icons.Default.Videocam
        isMissed -> Icons.AutoMirrored.Filled.CallMissed
        isIncoming -> Icons.AutoMirrored.Filled.CallReceived
        isOutgoing -> Icons.AutoMirrored.Filled.CallMade
        else -> Icons.Default.Call
    }
    
    val color = if (isMissed || isBlocked) Color.Red else if (isOutgoing) Color(0xFF1E88E5) else WAGreen
    val text = when (messageType) {
        "CALL_MISSED", "CALL_VIDEO_MISSED" -> "Missed call"
        "CALL_INCOMING", "CALL_VIDEO_INCOMING" -> "Incoming call"
        "CALL_OUTGOING", "CALL_VIDEO_OUTGOING" -> "Outgoing call"
        "CALL_ONGOING", "CALL_VIDEO_ONGOING" -> "Ongoing call"
        "CALL_BLOCKED" -> "Blocked call"
        "CALL_REJECTED" -> "Rejected call"
        else -> "Call"
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        androidx.compose.material3.Surface(
            shape = CircleShape,
            color = color.copy(alpha = 0.15f),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = textColor
        )
        Spacer(Modifier.width(16.dp))
    }
}

@Composable
private fun ReplyBubble(sender: String?, text: String?, isDark: Boolean) {
    val bgColor = if (isDark) Color.Black.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.06f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .height(IntrinsicSize.Min)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(WATeal)
        )
        Column(modifier = Modifier.padding(8.dp)) {
            if (sender != null) {
                Text(
                    sender,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = WATeal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (text != null) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isDark) Color.LightGray else Color(0xFF54656F)
                )
            }
        }
    }
}

@Composable
private fun ReactionBadge(reactions: String, isMe: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .offset(x = if (isMe) (-6).dp else 6.dp, y = (-14).dp)
            .padding(horizontal = 4.dp)
            .clickable { onClick() },
        contentAlignment = if (isMe) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Text(
                text = reactions,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                fontSize = 20.sp,
                lineHeight = 24.sp
            )
        }
    }
}


@Composable
private fun ParticipantDetailDialog(
    name: String,
    phone: String?,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 8.dp,
            modifier = Modifier
                .width(320.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Gradient banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .background(
                            brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                listOf(WATeal, WATeal.copy(alpha = 0.7f))
                            )
                        ),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    AvatarCircle(
                        name = name,
                        size = 72.dp,
                        modifier = Modifier.offset(y = 36.dp)
                    )
                }
                Spacer(Modifier.height(44.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                if (phone != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "📞 $phone",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = WATeal),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.padding(bottom = 20.dp)
                ) {
                    Text("Close", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun MessageDetailDialog(
    msg: MessageEntity,
    appPackageName: String,
    onDismiss: () -> Unit
) {
    val dateFmt = remember { java.text.SimpleDateFormat("EEE, dd MMM yyyy", java.util.Locale.getDefault()) }
    val timeFmt = remember { java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()) }
    val appName = when (appPackageName) {
        "com.whatsapp" -> "WhatsApp"
        "com.whatsapp.w4b" -> "WhatsApp Business"
        "com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging" -> "Text Messages"
        "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram" -> "Telegram"
        else -> appPackageName
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 8.dp,
            modifier = Modifier.width(320.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Banner with sender avatar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .background(
                            brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                listOf(Color(0xFF2D6A4F), Color(0xFF52B788))
                            )
                        ),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    AvatarCircle(
                        name = msg.sender ?: "?",
                        size = 72.dp,
                        modifier = Modifier.offset(y = 36.dp)
                    )
                }
                Spacer(Modifier.height(44.dp))
                Text(
                    text = msg.sender ?: "Unknown",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                // Metadata rows
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailRow(label = "Date", value = dateFmt.format(java.util.Date(msg.postTime)))
                    DetailRow(label = "Time", value = timeFmt.format(java.util.Date(msg.postTime)))
                    DetailRow(label = "App", value = appName)
                    if (!msg.senderPhone.isNullOrBlank()) {
                        DetailRow(label = "Phone", value = msg.senderPhone)
                    }
                    DetailRow(label = "Type", value = msg.messageType.lowercase().replaceFirstChar { it.uppercase() })
                    if (msg.isFromMe) DetailRow(label = "Direction", value = "Sent by you")
                    if (!msg.reactions.isNullOrBlank()) DetailRow(label = "Reactions", value = msg.reactions)
                }
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = WATeal),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.padding(bottom = 20.dp)
                ) {
                    Text("Close", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

// ── Media content sub-composables ─────────────────────────────────────────────

@Composable
private fun ImageContent(
    path: String?,
    caption: String?,
    textColor: Color,
    onImageClick: (String) -> Unit
) {
    if (path != null) {
        AsyncImage(
            model = File(path),
            contentDescription = "Image",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onImageClick(path) }
        )
        if (!caption.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(caption, color = textColor, style = MaterialTheme.typography.bodySmall)
        }
    } else {
        Text("📷 Photo (not saved)", color = textColor.copy(alpha = 0.7f))
    }
}

@Composable
private fun StickerContent(path: String?) {
    if (path != null) {
        AsyncImage(
            model = File(path),
            contentDescription = "Sticker",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(120.dp)
        )
    } else {
        Text("🎭 Sticker", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun VideoContent(path: String?, textColor: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.75f)),
        contentAlignment = Alignment.Center
    ) {
        if (path != null) {
            AsyncImage(
                model = coil.request.ImageRequest.Builder(LocalContext.current)
                    .data(File(path))
                    .crossfade(true)
                    .build(),
                contentDescription = "Video thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Icon(
            Icons.Default.PlayCircle,
            contentDescription = "Play video",
            tint = Color.White,
            modifier = Modifier.size(48.dp)
        )
    }
    Spacer(Modifier.height(2.dp))
    Text(
        if (path != null) "🎬 " + File(path).name else "🎬 Video (not saved)",
        style = MaterialTheme.typography.labelSmall,
        color = textColor.copy(alpha = 0.7f)
    )
}

@Composable
private fun AudioContent(path: String?, caption: String?, textColor: Color) {
    if (path != null) {
        MediaPlayerBar(path = path)
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🎙️ Voice note (not saved)", color = textColor.copy(alpha = 0.7f))
        }
    }
    if (!caption.isNullOrBlank()) {
        Spacer(Modifier.height(2.dp))
        Text(caption, color = textColor, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun DocumentContent(path: String?, caption: String?, textColor: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.06f))
            .padding(8.dp)
    ) {
        Icon(
            Icons.Default.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp)
        )
        Column {
            Text(
                if (path != null) File(path).name else (caption ?: "Document"),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 2
            )
            if (!caption.isNullOrBlank() && path != null) {
                Text(caption, style = MaterialTheme.typography.labelSmall, color = textColor.copy(alpha = 0.7f))
            }
        }
    }
}
@Composable
fun ReactionSendersDialog(
    message: MessageEntity,
    allMessages: List<MessageEntity>,
    onDismiss: () -> Unit
) {
    // Attempt to figure out the text that was reacted to
    val reactionInfo = parseReactionMessage(message.messageText)
    val targetText = reactionInfo?.second ?: message.messageText

    // Find all messages that look like reactions targeting this text
    // Or if the sender itself says "reacted to your message" for Teams
    val relatedReactions = allMessages.filter { m ->
        val mInfo = parseReactionMessage(m.messageText)
        if (mInfo != null && mInfo.second == targetText) return@filter true
        if (m.sender?.contains("reacted to your message") == true && m.messageText == targetText) return@filter true
        false
    }

    val finalReactions = if (relatedReactions.isEmpty() && reactionInfo != null) {
        listOf(message)
    } else {
        relatedReactions
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("Reactions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(16.dp))

                if (finalReactions.isEmpty()) {
                    // Fallback to msg.reactions text or fallback sender
                    val fallbackEmoji = message.reactions ?: reactionInfo?.first ?: "Reaction"
                    val fallbackSender = message.sender ?: "Someone"
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(fallbackEmoji, fontSize = 24.sp)
                        Spacer(Modifier.width(12.dp))
                        Text(fallbackSender, style = MaterialTheme.typography.bodyLarge)
                    }
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        items(finalReactions) { rm ->
                            val rInfo = parseReactionMessage(rm.messageText)
                            // If Teams, extract name before "+ X others reacted"
                            val teamsSender = if (rm.sender?.contains("reacted to your message") == true) {
                                val idx = rm.sender.indexOf(" reacted to your message")
                                if (idx > 0) rm.sender.substring(0, idx) else rm.sender
                            } else null

                            val emoji = rInfo?.first ?: "👍"
                            val senderName = teamsSender ?: rm.sender ?: "Unknown"

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(emoji, fontSize = 24.sp)
                                Spacer(Modifier.width(16.dp))
                                Text(senderName, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            }
        }
    }
}
