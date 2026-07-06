package com.example.notificationexplorer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.notificationexplorer.db.AppDatabase
import com.example.notificationexplorer.db.ConversationSummary
import com.example.notificationexplorer.db.MessageEntity
import com.example.notificationexplorer.ui.AppTheme
import com.example.notificationexplorer.ui.AvatarCircle
import com.example.notificationexplorer.ui.GradientEnd
import com.example.notificationexplorer.ui.GradientStart
import com.example.notificationexplorer.ui.WAGray
import com.example.notificationexplorer.ui.WAGreen
import com.example.notificationexplorer.ui.WATeal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost()
                }
            }
        }
    }
}

// ── Navigation ────────────────────────────────────────────────────────────────

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(navController)
        }
        composable("folder/{folderType}") { back ->
            val folderType = back.arguments?.getString("folderType") ?: ""
            FolderScreen(folderType = folderType, navController = navController)
        }
        composable("import") {
            ImportScreen(onDone = { navController.popBackStack() })
        }
        composable("chat/{packageName}/{title}") { back ->
            val encodedTitle = back.arguments?.getString("title") ?: ""
            val encodedPackage = back.arguments?.getString("packageName") ?: ""
            val realTitle = if (encodedTitle == "__EMPTY__") "" else Uri.decode(encodedTitle)
            ChatDetailScreen(
                title  = realTitle,
                packageName = Uri.decode(encodedPackage),
                onBack = { navController.popBackStack() }
            )
        }
    }
}

// ── Home Screen (Folders Dashboard) ──────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(navController: NavHostController) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }

    val summaries by remember { db.messageDao().getConversationSummaries() }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val totalCount by remember { db.messageDao().getTotalCount() }
        .collectAsStateWithLifecycle(initialValue = 0)

    // Re-check permissions each time the screen resumes
    var listenerEnabled by remember { mutableStateOf(isListenerEnabled(context)) }
    var listenerConnected by remember { mutableStateOf(NotificationListener.connected) }
    var batteryOptIgnored by remember { mutableStateOf(isBatteryOptimizationIgnored(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                listenerEnabled = isListenerEnabled(context)
                listenerConnected = NotificationListener.connected
                batteryOptIgnored = isBatteryOptimizationIgnored(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val callCount by remember { db.messageDao().getTotalCallCount() }
        .collectAsStateWithLifecycle(initialValue = 0)

    val unreadCallCount by remember { db.messageDao().getUnreadCallCount() }
        .collectAsStateWithLifecycle(initialValue = 0)

    val whatsappChats = summaries.filter { it.packageName == "com.whatsapp" }
    val whatsappBizChats = summaries.filter { it.packageName == "com.whatsapp.w4b" }
    val smsChats = summaries.filter {
        it.packageName in listOf("com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging")
    }
    val telegramChats = summaries.filter {
        it.packageName in listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus")
    }
    val otherChats = summaries.filter {
        it.packageName !in listOf(
            "com.whatsapp", "com.whatsapp.w4b",
            "com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging",
            "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus",
            "com.google.android.dialer", "com.android.phone",
            "com.samsung.android.incallui", "com.oneplus.dialer", "com.motorola.incallui"
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notification Explorer", color = Color.White, fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { navController.navigate("import") }) {
                        Icon(Icons.Default.Add, "Import Chat", tint = Color.White)
                    }
                },
                modifier = Modifier.background(
                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                        colors = listOf(GradientStart, GradientEnd)
                    )
                ),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // ── Listener banner ───────────────────────────────────────────────
            if (!listenerEnabled) {
                StatusBanner(
                    title = "Notification access is OFF",
                    subtitle = "No notifications are being recorded.",
                    buttonText = "Enable",
                    icon = Icons.Default.NotificationsOff,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                )
            } else if (!batteryOptIgnored) {
                StatusBanner(
                    title = "Battery Optimization is ON",
                    subtitle = "Background recording may stop.",
                    buttonText = "Fix",
                    icon = Icons.Default.Warning,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    }
                )
            }

            // Stats row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${summaries.map { "${it.packageName}_${it.conversationTitle}" }.distinct().size} active threads",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "$totalCount total messages",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (listenerConnected) {
                    Text(
                        "● Live Recording",
                        style = MaterialTheme.typography.labelMedium,
                        color = WAGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Folders list
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    FolderCard(
                        name = "WhatsApp",
                        chatCount = whatsappChats.size,
                        unreadCount = whatsappChats.sumOf { it.cnt },
                        icon = Icons.Default.Chat,
                        color = Color(0xFF25D366),
                        onClick = { navController.navigate("folder/whatsapp") }
                    )
                }
                item {
                    FolderCard(
                        name = "WhatsApp Business",
                        chatCount = whatsappBizChats.size,
                        unreadCount = whatsappBizChats.sumOf { it.cnt },
                        icon = Icons.Default.Business,
                        color = Color(0xFF075E54),
                        onClick = { navController.navigate("folder/whatsapp_biz") }
                    )
                }
                item {
                    FolderCard(
                        name = "Text Messages",
                        chatCount = smsChats.size,
                        unreadCount = smsChats.sumOf { it.cnt },
                        icon = Icons.Default.Sms,
                        color = Color(0xFF1A73E8),
                        onClick = { navController.navigate("folder/sms") }
                    )
                }
                item {
                    FolderCard(
                        name = "Telegram",
                        chatCount = telegramChats.size,
                        unreadCount = telegramChats.sumOf { it.cnt },
                        icon = Icons.Default.Send,
                        color = Color(0xFF24A1DE),
                        onClick = { navController.navigate("folder/telegram") }
                    )
                }
                item {
                    FolderCard(
                        name        = "Calls",
                        chatCount   = callCount,
                        unreadCount = unreadCallCount,
                        icon        = Icons.Default.Call,
                        color       = Color(0xFFE53935),
                        onClick     = { navController.navigate("folder/calls") }
                    )
                }
                if (otherChats.isNotEmpty()) {
                    item {
                        FolderCard(
                            name = "Other Apps",
                            chatCount = otherChats.size,
                            unreadCount = otherChats.sumOf { it.cnt },
                            icon = Icons.Default.Apps,
                            color = Color(0xFF607D8B),
                            onClick = { navController.navigate("folder/other") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FolderCard(
    name: String,
    chatCount: Int,
    unreadCount: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "$chatCount conversations",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (unreadCount > 0) {
                Badge(
                    containerColor = WAGreen,
                    contentColor = Color.White,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Text(
                        if (unreadCount > 99) "99+" else unreadCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

// ── Folder Screen (Chats List) ───────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderScreen(folderType: String, navController: NavHostController) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    val packageNames = remember(folderType) {
        when (folderType) {
            "whatsapp" -> listOf("com.whatsapp")
            "whatsapp_biz" -> listOf("com.whatsapp.w4b")
            "sms" -> listOf("com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging")
            "telegram" -> listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus")
            else -> emptyList()
        }
    }

    val summaries by remember(folderType, packageNames) {
        when (folderType) {
            "calls" -> db.messageDao().getCallConversationSummaries()
            "other" -> db.messageDao().getOtherConversationSummaries()
            else    -> db.messageDao().getConversationSummariesForPackage(packageNames)
        }
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var searchActive by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    
    val filteredSummaries = remember(summaries, query) {
        if (query.isBlank()) summaries
        else summaries.filter {
            it.conversationTitle?.contains(query, ignoreCase = true) == true
        }
    }

    var conversationToDelete by remember { mutableStateOf<ConversationSummary?>(null) }

    if (conversationToDelete != null) {
        AlertDialog(
            onDismissRequest = { conversationToDelete = null },
            title = { Text("Delete Thread") },
            text = { Text("Are you sure you want to delete the entire conversation with '${conversationToDelete?.conversationTitle ?: "Unknown"}' permanently?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val toDel = conversationToDelete
                        if (toDel != null) {
                            scope.launch {
                                db.messageDao().deleteConversation(toDel.conversationTitle, toDel.packageName)
                                conversationToDelete = null
                            }
                        }
                    }
                ) {
                    Text("Delete", color = Color.Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { conversationToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        if (!searchActive) {
                            Text(
                                text = when (folderType) {
                                    "whatsapp"     -> "WhatsApp Chats"
                                    "whatsapp_biz" -> "WhatsApp Business Chats"
                                    "sms"          -> "Text Messages"
                                    "calls"        -> "Calls"
                                    else           -> "Other Notifications"
                                },
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            if (searchActive) {
                                searchActive = false
                                query = ""
                            } else {
                                navController.popBackStack()
                            }
                        }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                    },
                    actions = {
                        if (!searchActive) {
                            IconButton(onClick = { searchActive = true }) {
                                Icon(Icons.Default.Search, "Search", tint = Color.White)
                            }
                        } else {
                            IconButton(onClick = { searchActive = false; query = "" }) {
                                Icon(Icons.Default.Close, "Close search", tint = Color.White)
                            }
                        }
                    },
                    modifier = Modifier.background(
                        brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                            colors = listOf(GradientStart, GradientEnd)
                        )
                    ),
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
                AnimatedVisibility(
                    visible = searchActive,
                    enter = expandVertically(),
                    exit = shrinkVertically()
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search chats…") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(WATeal)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor   = Color.White,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.6f),
                            focusedTextColor     = Color.White,
                            unfocusedTextColor   = Color.White,
                            cursorColor          = Color.White
                        ),
                        shape = RoundedCornerShape(24.dp)
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (filteredSummaries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (query.isNotBlank()) "No results found for \"$query\""
                        else "No conversations captured in this folder yet.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(filteredSummaries, key = { "${it.packageName}_${it.conversationTitle ?: "null"}" }) { s ->
                        ConversationRow(
                            summary = s,
                            onClick = {
                                val safeTitle = if (s.conversationTitle.isNullOrBlank()) "__EMPTY__" else s.conversationTitle
                                navController.navigate("chat/${Uri.encode(s.packageName)}/${Uri.encode(safeTitle)}")
                            },
                            onClearClick = {
                                scope.launch {
                                    db.messageDao().clearConversation(s.conversationTitle, s.packageName)
                                    val now = System.currentTimeMillis()
                                    db.messageDao().insert(MessageEntity(
                                        packageName = s.packageName,
                                        conversationTitle = s.conversationTitle,
                                        sender = null,
                                        messageText = "Messages cleared",
                                        messageType = "SYSTEM",
                                        mediaPath = null,
                                        timestamp = now,
                                        notificationKey = null,
                                        postTime = now,
                                        dedupeKey = "CLEAR_${s.conversationTitle}_$now",
                                        isReadMessage = true
                                    ))
                                }
                            },
                            onDeleteClick = {
                                conversationToDelete = s
                            },
                            onExportJsonClick = {
                                scope.launch {
                                    val msgs = db.messageDao().getMessagesForConversation(s.conversationTitle, s.packageName).first()
                                    ExportUtils.exportChatAsJson(context, s.conversationTitle ?: "Unknown", msgs)
                                }
                            },
                            onExportPdfClick = {
                                scope.launch {
                                    val msgs = db.messageDao().getMessagesForConversation(s.conversationTitle, s.packageName).first()
                                    ExportUtils.exportChatAsPdf(context, s.conversationTitle ?: "Unknown", msgs)
                                }
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 74.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ConversationRow(
    summary: ConversationSummary,
    onClick: () -> Unit,
    onClearClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onExportJsonClick: () -> Unit,
    onExportPdfClick: () -> Unit
) {
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFmt = remember { SimpleDateFormat("dd/MM/yy", Locale.getDefault()) }

    val now = System.currentTimeMillis()
    val isToday = summary.lastTime > now - 24 * 60 * 60 * 1000L
    val timeStr = if (isToday) timeFmt.format(Date(summary.lastTime))
                  else dateFmt.format(Date(summary.lastTime))
                  
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AvatarCircle(name = summary.conversationTitle, size = 50.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    summary.conversationTitle ?: "Unknown",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = WAGray
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val isCall = summary.lastText?.startsWith("CALL_") == true
                val callText = if (isCall) {
                    when (summary.lastText) {
                        "CALL_MISSED", "CALL_VIDEO_MISSED" -> "Missed Call"
                        "CALL_INCOMING", "CALL_VIDEO_INCOMING" -> "Incoming Call"
                        "CALL_OUTGOING", "CALL_VIDEO_OUTGOING" -> "Outgoing Call"
                        else -> "Call"
                    }
                } else {
                    summary.lastText ?: ""
                }
                
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    if (isCall) {
                        val isMissed = summary.lastText?.contains("MISSED") == true
                        val callIcon = when {
                            isMissed -> Icons.Default.CallMissed
                            summary.lastText?.contains("OUTGOING") == true -> Icons.Default.CallMade
                            else -> Icons.Default.CallReceived
                        }
                        val callColor = if (isMissed) Color.Red else WAGreen
                        Icon(callIcon, contentDescription = null, tint = callColor, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        callText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (summary.cnt > 0) {
                        Badge(
                            containerColor = WAGreen,
                            contentColor = Color.White
                        ) {
                            Text(
                                if (summary.cnt > 999) "999+" else summary.cnt.toString(),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "More Options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Clear Messages") },
                                onClick = { showMenu = false; onClearClick() }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete Thread") },
                                onClick = { showMenu = false; onDeleteClick() }
                            )
                            DropdownMenuItem(
                                text = { Text("Export as JSON") },
                                onClick = { showMenu = false; onExportJsonClick() }
                            )
                            DropdownMenuItem(
                                text = { Text("Export as PDF") },
                                onClick = { showMenu = false; onExportPdfClick() }
                            )
                        }
                    }
                }
            }
        }
    }
}

// ── General Components & Banners ─────────────────────────────────────────────

@Composable
private fun StatusBanner(
    title: String,
    subtitle: String,
    buttonText: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    subtitle,
                    color = contentColor,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = contentColor
                )
            ) {
                Text(buttonText, color = containerColor)
            }
        }
    }
}

// ── Utilities ─────────────────────────────────────────────────────────────────

private fun isListenerEnabled(context: android.content.Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

private fun isBatteryOptimizationIgnored(context: android.content.Context): Boolean {
    val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}
