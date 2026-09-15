package com.sinpin.notificationexplorer

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.outlined.Home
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateListOf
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sinpin.notificationexplorer.db.AppDatabase
import com.sinpin.notificationexplorer.db.ConversationSummary
import com.sinpin.notificationexplorer.db.MessageEntity
import com.sinpin.notificationexplorer.R
import com.sinpin.notificationexplorer.ui.AppTheme
import com.sinpin.notificationexplorer.ui.AvatarCircle
import com.sinpin.notificationexplorer.ui.GradientEnd
import com.sinpin.notificationexplorer.ui.GradientStart
import com.sinpin.notificationexplorer.ui.WAGray
import com.sinpin.notificationexplorer.ui.WAGreen
import com.sinpin.notificationexplorer.ui.WATeal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Run database maintenance on startup
        val db = AppDatabase.getInstance(applicationContext)
        val scope = kotlinx.coroutines.MainScope()
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val titles = db.messageDao().getAllUniqueTitles()
                for (oldTitle in titles) {
                    val clean = ChatUtils.cleanConversationTitle(oldTitle)
                    if (clean != null && clean != oldTitle) {
                        android.util.Log.d("Maintenance", "Merging thread: '${ChatUtils.escapeString(oldTitle)}' -> '$clean'")
                        db.messageDao().updateConversationTitle(oldTitle, clean)
                    }
                }
                db.messageDao().deduplicate()
                db.messageDao().cleanupDuplicateCalls()
                
                // Teams message migration
                try {
                    val teamsMessages = db.messageDao().getMessagesForConversation("Teams", "com.microsoft.teams").first()
                    for (msg in teamsMessages) {
                        val rawTitle = msg.sender
                        if (rawTitle != null && rawTitle != "System") {
                            val (newTitle, newSender) = ChatUtils.parseTeamsTitle(rawTitle)
                            if (newTitle != null && newTitle != "Teams") {
                                db.messageDao().updateTeamsMessage(msg.id, newTitle, newSender)
                            }
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("Maintenance", "Error migrating TEAMS messages", e)
                }

                // SMS/Call message migration to unify contacts
                try {
                    val smsCallMessages = db.messageDao().getSmsAndCallMessages()
                    for (msg in smsCallMessages) {
                        val rawNameOrNum = msg.senderPhone ?: msg.sender ?: msg.conversationTitle
                        if (rawNameOrNum != null) {
                            val unifiedName = ContactUtils.resolveContactName(applicationContext, rawNameOrNum)
                            val unifiedPkg = if (msg.appVariant == "SMS") "com.google.android.apps.messaging" else "com.google.android.dialer"
                            if (unifiedName != msg.conversationTitle || unifiedPkg != msg.packageName || unifiedName != msg.sender) {
                                db.messageDao().updateSmsOrCallMessage(msg.id, unifiedName, unifiedName, unifiedPkg)
                            }
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("Maintenance", "Error migrating SMS/Call messages", e)
                }
            } catch (e: Exception) {
                android.util.Log.e("Maintenance", "Error during startup maintenance", e)
            }
        }

        setContent {
            val context = this
            val themeMode = com.sinpin.notificationexplorer.settings.SettingsManager.getThemeMode(context)
            val systemDark = isSystemInDarkTheme()
            val isDark = when (themeMode) {
                1 -> false   // Light
                2 -> true    // Dark
                else -> systemDark  // System default
            }
            AppTheme(darkTheme = isDark) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost()
                }
            }
        }
    }
}
@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val context = androidx.compose.ui.platform.LocalContext.current
    
    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { /* role result handled silently */ }
    )

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { permissions ->
            kotlinx.coroutines.MainScope().launch {
                if (permissions[Manifest.permission.READ_CALL_LOG] == true &&
                    com.sinpin.notificationexplorer.settings.SettingsManager.isCallLogSyncEnabled(context)) {
                    CallLogSyncManager.syncAllCalls(context)
                }
                if (permissions[Manifest.permission.READ_SMS] == true &&
                    com.sinpin.notificationexplorer.settings.SettingsManager.isSmsSyncEnabled(context)) {
                    SmsSyncManager.syncSmsMessages(context)
                }
            }
        }
    )

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null) {
                if (!roleManager.isRoleHeld(RoleManager.ROLE_SMS)) {
                    val smsIntent = roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
                    roleLauncher.launch(smsIntent)
                }
                if (!roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) {
                    val dialerIntent = roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
                    roleLauncher.launch(dialerIntent)
                }
            }
        }
        val permissionsToRequest = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.READ_CALL_LOG)
        } else if (com.sinpin.notificationexplorer.settings.SettingsManager.isCallLogSyncEnabled(context)) {
            kotlinx.coroutines.MainScope().launch {
                CallLogSyncManager.syncAllCalls(context)
            }
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.READ_SMS)
        } else if (com.sinpin.notificationexplorer.settings.SettingsManager.isSmsSyncEnabled(context)) {
            kotlinx.coroutines.MainScope().launch {
                SmsSyncManager.syncSmsMessages(context)
            }
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.READ_CONTACTS)
        }
        if (permissionsToRequest.isNotEmpty()) {
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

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
        composable("settings") {
            com.sinpin.notificationexplorer.ui.SettingsScreen(onBack = { navController.popBackStack() })
        }
        composable("shortcuts") {
            com.sinpin.notificationexplorer.ui.ShortcutsScreen(onBack = { navController.popBackStack() })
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
data class FolderItemData(
    val name: String,
    val chatCount: Int,
    val unreadCount: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val color: Color,
    val lastTime: Long,
    val onClick: () -> Unit,
    val onClearClick: (() -> Unit)? = null,
    val onExportJsonClick: (() -> Unit)? = null,
    val onMarkAllReadClick: (() -> Unit)? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(navController: NavHostController) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    // ---------- Sorting state has been moved down ----------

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

    val blockedCallCount by remember { db.messageDao().getBlockedCallCount() }
        .collectAsStateWithLifecycle(initialValue = 0)

    val unreadBlockedCallCount by remember { db.messageDao().getUnreadBlockedCallCount() }
        .collectAsStateWithLifecycle(initialValue = 0)
        
    val importantSummaries by remember { db.messageDao().getImportantConversationSummaries() }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val totalUnreadCount by remember { db.messageDao().getTotalUnreadCount() }
        .collectAsStateWithLifecycle(initialValue = 0)

    val whatsappChats = summaries.filter { it.packageName in listOf("com.whatsapp", "com.whatsapp.w4b") }
    val gmailChats = summaries.filter { it.packageName == "com.google.android.gm" }
    val teamsChats = summaries.filter { it.packageName == "com.microsoft.teams" }
    val outlookChats = summaries.filter { it.packageName == "com.microsoft.office.outlook" }
    val smsChats = summaries.filter {
        it.packageName in listOf("com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging")
    }
    val telegramChats = summaries.filter {
        it.packageName in listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram")
    }
    val facebookChats = summaries.filter {
        it.packageName in listOf("com.facebook.orca", "com.facebook.mlite")
    }
    val fongoChats = summaries.filter { it.packageName == "com.fongo.dellvoice" }
    val textFreeChats = summaries.filter {
        it.packageName in listOf("com.pinger.textfree", "com.pinger.textfree.call")
    }
    val houseSigmaChats = summaries.filter { it.packageName == "com.housesigma.android" }
    val financePackages = listOf(
        "com.rbc.mobile.android", "com.td.mbna", "com.cibc.android.mobi",
        "com.scotiabank.banking", "com.bmo.mobile", "com.interac.android.etransfer",
        "com.google.android.apps.walletnfcrel", "com.google.android.gms",
        "com.paypal.android.p2pmobile"
    )
    val financeChats = summaries.filter { it.packageName in financePackages }
    val otherChats = summaries.filter {
        it.packageName !in listOf(
            "com.whatsapp", "com.whatsapp.w4b",
            "com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging",
            "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram",
            "com.google.android.dialer", "com.android.phone",
            "com.samsung.android.incallui", "com.oneplus.dialer", "com.motorola.incallui",
            "com.google.android.gm", "com.microsoft.teams", "com.microsoft.office.outlook",
            "com.facebook.orca", "com.facebook.mlite",
            "com.fongo.dellvoice", "com.pinger.textfree", "com.pinger.textfree.call",
            "com.housesigma.android"
        ) + financePackages
    }

    val prefs = remember { context.getSharedPreferences("notification_explorer_prefs", android.content.Context.MODE_PRIVATE) }
    var sortMode by remember { 
        mutableStateOf(FolderSortMode.valueOf(prefs.getString("folder_sort_mode", FolderSortMode.RECENT.name) ?: FolderSortMode.RECENT.name)) 
    }
    // comma-separated folder names for custom order
    var customOrderList by remember { 
        mutableStateOf(prefs.getString("custom_folder_order", "")?.split(",")?.filter { it.isNotBlank() } ?: emptyList()) 
    }

    fun saveSortMode(mode: FolderSortMode) {
        sortMode = mode
        prefs.edit().putString("folder_sort_mode", mode.name).apply()
    }

    fun saveCustomOrder(order: List<String>) {
        customOrderList = order
        prefs.edit().putString("custom_folder_order", order.joinToString(",")).apply()
    }

    // Helper: latest timestamp across a group of summaries
    fun latestTime(group: List<ConversationSummary>) = group.maxOfOrNull { it.lastTime } ?: 0L

    // Build a list of all folders with their latest timestamp so we can sort them
    val allFolders = buildList<FolderItemData> {
        add(FolderItemData(
            name = "WhatsApp", chatCount = whatsappChats.size,
            unreadCount = whatsappChats.sumOf { it.cnt },
            icon = Icons.AutoMirrored.Filled.Chat, color = Color(0xFF25D366),
            lastTime = latestTime(whatsappChats),
            onClick = { navController.navigate("folder/whatsapp") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { whatsappChats.forEach { db.messageDao().clearConversation(it.conversationTitle, it.packageName) } } },
            onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.whatsapp", "com.whatsapp.w4b")).first(); ExportUtils.exportFolderAsJson(context, "WhatsApp", msgs) } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.whatsapp", "com.whatsapp.w4b")) } }
        ))
        add(FolderItemData(
            name = "Gmail", chatCount = gmailChats.size,
            unreadCount = gmailChats.sumOf { it.cnt },
            icon = Icons.Default.Apps, color = Color(0xFFEA4335),
            lastTime = latestTime(gmailChats),
            onClick = { navController.navigate("folder/gmail") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { gmailChats.forEach { db.messageDao().clearConversation(it.conversationTitle, it.packageName) } } },
            onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.google.android.gm")).first(); ExportUtils.exportFolderAsJson(context, "Gmail", msgs) } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.google.android.gm")) } }
        ))
        add(FolderItemData(
            name = "Teams", chatCount = teamsChats.size,
            unreadCount = teamsChats.sumOf { it.cnt },
            icon = Icons.Default.Apps, color = Color(0xFF4B53BC),
            lastTime = latestTime(teamsChats),
            onClick = { navController.navigate("folder/teams") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { teamsChats.forEach { db.messageDao().clearConversation(it.conversationTitle, it.packageName) } } },
            onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.microsoft.teams")).first(); ExportUtils.exportFolderAsJson(context, "Teams", msgs) } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.microsoft.teams")) } }
        ))
        add(FolderItemData(
            name = "Outlook", chatCount = outlookChats.size,
            unreadCount = outlookChats.sumOf { it.cnt },
            icon = Icons.Default.Apps, color = Color(0xFF0078D4),
            lastTime = latestTime(outlookChats),
            onClick = { navController.navigate("folder/outlook") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { outlookChats.forEach { db.messageDao().clearConversation(it.conversationTitle, it.packageName) } } },
            onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.microsoft.office.outlook")).first(); ExportUtils.exportFolderAsJson(context, "Outlook", msgs) } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.microsoft.office.outlook")) } }
        ))
        add(FolderItemData(
            name = "Text Messages", chatCount = smsChats.size,
            unreadCount = smsChats.sumOf { it.cnt },
            icon = Icons.Default.Sms, color = Color(0xFF1A73E8),
            lastTime = latestTime(smsChats),
            onClick = { navController.navigate("folder/sms") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { smsChats.forEach { db.messageDao().clearConversation(it.conversationTitle, it.packageName) } } },
            onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging")).first(); ExportUtils.exportFolderAsJson(context, "Text Messages", msgs) } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging")) } }
        ))
        add(FolderItemData(
            name = "Finance", chatCount = financeChats.size,
            unreadCount = financeChats.sumOf { it.cnt },
            icon = Icons.Default.AccountBalance, color = Color(0xFFF9A825),
            lastTime = latestTime(financeChats),
            onClick = { navController.navigate("folder/finance") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { financeChats.forEach { db.messageDao().clearConversation(it.conversationTitle, it.packageName) } } },
            onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(financePackages).first(); ExportUtils.exportFolderAsJson(context, "Finance", msgs) } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(financePackages) } }
        ))
        add(FolderItemData(
            name = "Telegram", chatCount = telegramChats.size,
            unreadCount = telegramChats.sumOf { it.cnt },
            icon = Icons.AutoMirrored.Filled.Send, color = Color(0xFF24A1DE),
            lastTime = latestTime(telegramChats),
            onClick = { navController.navigate("folder/telegram") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { telegramChats.forEach { db.messageDao().clearConversation(it.conversationTitle, it.packageName) } } },
            onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram")).first(); ExportUtils.exportFolderAsJson(context, "Telegram", msgs) } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram")) } }
        ))
        add(FolderItemData(
            name = "Facebook Messenger", chatCount = facebookChats.size,
            unreadCount = facebookChats.sumOf { it.cnt },
            icon = Icons.AutoMirrored.Filled.Chat, color = Color(0xFF0099FF),
            lastTime = latestTime(facebookChats),
            onClick = { navController.navigate("folder/facebook") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { facebookChats.forEach { db.messageDao().clearConversation(it.conversationTitle, it.packageName) } } },
            onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.facebook.orca", "com.facebook.mlite")).first(); ExportUtils.exportFolderAsJson(context, "Facebook Messenger", msgs) } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.facebook.orca", "com.facebook.mlite")) } }
        ))
        add(FolderItemData(
            name = "Fongo", chatCount = fongoChats.size,
            unreadCount = fongoChats.sumOf { it.cnt },
            icon = Icons.Default.Phone, color = Color(0xFFEF5350),
            lastTime = latestTime(fongoChats),
            onClick = { navController.navigate("folder/fongo") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { fongoChats.forEach { db.messageDao().clearConversation(it.conversationTitle, it.packageName) } } },
            onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.fongo.dellvoice")).first(); ExportUtils.exportFolderAsJson(context, "Fongo", msgs) } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.fongo.dellvoice")) } }
        ))
        add(FolderItemData(
            name = "TextFree", chatCount = textFreeChats.size,
            unreadCount = textFreeChats.sumOf { it.cnt },
            icon = Icons.Default.Chat, color = Color(0xFF8E24AA),
            lastTime = latestTime(textFreeChats),
            onClick = { navController.navigate("folder/textfree") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { textFreeChats.forEach { db.messageDao().clearConversation(it.conversationTitle, it.packageName) } } },
            onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.pinger.textfree", "com.pinger.textfree.call")).first(); ExportUtils.exportFolderAsJson(context, "TextFree", msgs) } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.pinger.textfree", "com.pinger.textfree.call")) } }
        ))
        // Calls uses its own count, give it the most recent call timestamp placeholder
        add(FolderItemData(
            name = "Calls", chatCount = callCount,
            unreadCount = unreadCallCount,
            icon = Icons.Default.Call, color = Color(0xFFE53935),
            lastTime = 0L, // will be shown but sorted by its actual time when data is loaded
            onClick = { navController.navigate("folder/calls") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { db.messageDao().clearAllCalls() } },
            onExportJsonClick = { scope.launch { val msgs = db.messageDao().getAllCalls().first(); ExportUtils.exportFolderAsJson(context, "Calls", msgs) } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markAllCallsAsRead() } }
        ))
        add(FolderItemData(
            name = "Blocked", chatCount = blockedCallCount,
            unreadCount = unreadBlockedCallCount,
            icon = Icons.Default.Block, color = Color(0xFF424242),
            lastTime = 0L,
            onClick = { navController.navigate("folder/blocked") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { db.messageDao().clearBlockedCalls() } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markAllBlockedCallsAsRead() } }
        ))
        if (houseSigmaChats.isNotEmpty()) add(FolderItemData(
            name = "HouseSigma", chatCount = houseSigmaChats.size,
            unreadCount = houseSigmaChats.sumOf { it.cnt },
            icon = Icons.Default.Business, color = Color(0xFF5C6BC0),
            lastTime = latestTime(houseSigmaChats),
            onClick = { navController.navigate("folder/housesigma") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { houseSigmaChats.forEach { db.messageDao().clearConversation(it.conversationTitle, it.packageName) } } },
            onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.housesigma.android")).first(); ExportUtils.exportFolderAsJson(context, "HouseSigma", msgs) } },
            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.housesigma.android")) } }
        ))
        if (otherChats.isNotEmpty()) add(FolderItemData(
            name = "Other Apps", chatCount = otherChats.size,
            unreadCount = otherChats.sumOf { it.cnt },
            icon = Icons.Default.Apps, color = Color(0xFF607D8B),
            lastTime = latestTime(otherChats),
            onClick = { navController.navigate("folder/other") },
            onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { otherChats.forEach { db.messageDao().clearConversation(it.conversationTitle, it.packageName) } } },
            onExportJsonClick = { scope.launch { val knownPackages = listOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging", "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram", "com.google.android.dialer", "com.android.phone", "com.samsung.android.incallui", "com.oneplus.dialer", "com.motorola.incallui", "com.google.android.gm", "com.microsoft.teams", "com.facebook.orca", "com.facebook.mlite", "com.fongo.dellvoice", "com.pinger.textfree", "com.pinger.textfree.call", "com.housesigma.android"); val msgs = db.messageDao().getMessagesExcludingPackages(knownPackages).first(); ExportUtils.exportFolderAsJson(context, "Other Apps", msgs) } },
            onMarkAllReadClick = { scope.launch { val knownPackages = listOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging", "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram", "com.google.android.dialer", "com.android.phone", "com.samsung.android.incallui", "com.oneplus.dialer", "com.motorola.incallui", "com.google.android.gm", "com.microsoft.teams", "com.facebook.orca", "com.facebook.mlite", "com.fongo.dellvoice", "com.pinger.textfree", "com.pinger.textfree.call", "com.housesigma.android"); db.messageDao().markOtherFolderAsRead(knownPackages) } }
        ))
    }
    
    val sortedFolders = remember(allFolders, sortMode, customOrderList) {
        when (sortMode) {
            FolderSortMode.ALPHABETICAL -> {
                allFolders.sortedBy { it.name.lowercase(Locale.getDefault()) }
            }
            FolderSortMode.RECENT -> {
                allFolders.sortedByDescending { it.lastTime }
            }
            FolderSortMode.CUSTOM -> {
                val customMap = customOrderList.withIndex().associate { it.value to it.index }
                allFolders.sortedWith(compareBy<FolderItemData> { customMap[it.name] ?: Int.MAX_VALUE }.thenByDescending { it.lastTime })
            }
        }
    }

    var showMenu by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var globalQuery by remember { mutableStateOf("") }
    val globalSearchResults by remember(globalQuery) {
        if (globalQuery.isBlank()) db.messageDao().search("")
        else db.messageDao().search(globalQuery)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(R.drawable.app_icon),
                            contentDescription = "App icon",
                            modifier = Modifier.size(30.dp).clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Notification Explorer", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    var showSortMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.Default.Sort, "Sort", tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Sort: Recent", fontWeight = if (sortMode == FolderSortMode.RECENT) FontWeight.Bold else FontWeight.Normal) },
                                onClick = { saveSortMode(FolderSortMode.RECENT); showSortMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Sort: Alphabetical", fontWeight = if (sortMode == FolderSortMode.ALPHABETICAL) FontWeight.Bold else FontWeight.Normal) },
                                onClick = { saveSortMode(FolderSortMode.ALPHABETICAL); showSortMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Sort: Custom", fontWeight = if (sortMode == FolderSortMode.CUSTOM) FontWeight.Bold else FontWeight.Normal) },
                                onClick = { 
                                    if (customOrderList.isEmpty()) saveCustomOrder(sortedFolders.map { it.name })
                                    saveSortMode(FolderSortMode.CUSTOM)
                                    showSortMenu = false 
                                }
                            )
                        }
                    }
                    IconButton(onClick = { showSearch = !showSearch }) {
                        Icon(Icons.Default.Search, "Search", tint = Color.White)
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
                                text = { Text("Import Chat Backup") },
                                onClick = {
                                    showMenu = false
                                    navController.navigate("import")
                                },
                                leadingIcon = { Icon(Icons.Default.Add, null) }
                            )
                            DropdownMenuItem(
                                text = { Text("Export All as JSON") },
                                onClick = {
                                    showMenu = false
                                    ExportUtils.exportAllChatsAsJson(context, db)
                                },
                                leadingIcon = { Icon(Icons.Default.Save, null) }
                            )
                            DropdownMenuItem(
                                text = { Text("Notification Shortcuts") },
                                onClick = {
                                    showMenu = false
                                    navController.navigate("shortcuts")
                                },
                                leadingIcon = { Icon(androidx.compose.material.icons.Icons.Default.Apps, null) }
                            )
                            DropdownMenuItem(
                                text = { Text("Settings") },
                                onClick = {
                                    showMenu = false
                                    navController.navigate("settings")
                                },
                                leadingIcon = { Icon(androidx.compose.material.icons.Icons.Default.Settings, null) }
                            )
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
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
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

            // ── Dashboard: New Messages Banner (always visible) ──────────────
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = if (totalUnreadCount > 0)
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    colors = listOf(GradientStart, GradientEnd)
                                )
                            else
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        MaterialTheme.colorScheme.surfaceVariant
                                    )
                                )
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Badge circle
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .background(
                                        color = if (totalUnreadCount > 0)
                                            Color.White.copy(alpha = 0.25f)
                                        else
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (totalUnreadCount > 0) {
                                    Text(
                                        text = if (totalUnreadCount > 999) "999+" else "$totalUnreadCount",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.DoneAll,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(
                                    text = if (totalUnreadCount > 0) "New Messages" else "All Caught Up",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (totalUnreadCount > 0) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (totalUnreadCount > 0)
                                        "$totalUnreadCount unread · tap ✓ to clear"
                                    else
                                        "No unread messages",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (totalUnreadCount > 0) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                        }
                        // Mark all read button
                        IconButton(
                            onClick = {
                                if (totalUnreadCount > 0) {
                                    scope.launch { db.messageDao().markAllMessagesAsRead() }
                                }
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .background(
                                    color = if (totalUnreadCount > 0)
                                        Color.White.copy(alpha = 0.2f)
                                    else
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                                    shape = CircleShape
                                )
                        ) {
                            Icon(
                                Icons.Default.DoneAll,
                                contentDescription = "Mark all as read",
                                tint = if (totalUnreadCount > 0) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(visible = showSearch) {
                OutlinedTextField(
                    value = globalQuery,
                    onValueChange = { globalQuery = it },
                    placeholder = { Text("Search all folders", style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailingIcon = {
                        if (globalQuery.isNotBlank()) {
                            IconButton(onClick = { globalQuery = "" }) {
                                Icon(Icons.Default.Close, "Clear search", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WAGreen,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            }

            if (globalQuery.isNotBlank()) {
                if (globalSearchResults.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No results for \"$globalQuery\"",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(globalSearchResults, key = { it.id }) { msg ->
                            MessageSearchResultRow(
                                message = msg,
                                onClick = {
                                    val safeTitle = if (msg.conversationTitle.isNullOrBlank()) "__EMPTY__" else msg.conversationTitle
                                    navController.navigate("chat/${Uri.encode(msg.packageName)}/${Uri.encode(safeTitle)}")
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 74.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Important folder always first (pinned)
                if (importantSummaries.isNotEmpty()) {
                    item {
                        FolderCard(
                            name = "Important",
                            chatCount = importantSummaries.size,
                            unreadCount = importantSummaries.sumOf { it.cnt },
                            icon = Icons.Default.PriorityHigh,
                            color = Color(0xFFFFB300),
                            isHighlighted = true,
                            onClick = { navController.navigate("folder/important") },
                            onClearClick = null,
                            onMarkAllReadClick = { scope.launch { db.messageDao().markImportantAsRead() } }
                        )
                    }
                }
                // All other folders sorted by chosen sort mode
                items(count = sortedFolders.size, key = { sortedFolders[it].name }) { index ->
                    val folder = sortedFolders[index]
                    FolderCard(
                        name = folder.name,
                        chatCount = folder.chatCount,
                        unreadCount = folder.unreadCount,
                        icon = folder.icon,
                        color = folder.color,
                        showMoveControls = sortMode == FolderSortMode.CUSTOM,
                        canMoveEarlier = index > 0,
                        canMoveLater = index < sortedFolders.size - 1,
                        onMoveEarlier = {
                            val newOrder = sortedFolders.map { it.name }.toMutableList()
                            val tmp = newOrder[index]
                            newOrder[index] = newOrder[index - 1]
                            newOrder[index - 1] = tmp
                            saveCustomOrder(newOrder)
                        },
                        onMoveLater = {
                            val newOrder = sortedFolders.map { it.name }.toMutableList()
                            val tmp = newOrder[index]
                            newOrder[index] = newOrder[index + 1]
                            newOrder[index + 1] = tmp
                            saveCustomOrder(newOrder)
                        },
                        onClick = folder.onClick,
                        onClearClick = folder.onClearClick,
                        onExportJsonClick = folder.onExportJsonClick,
                        onMarkAllReadClick = folder.onMarkAllReadClick
                    )
                }
            }
            } // end else (not searching)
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
    showMoveControls: Boolean = false,
    canMoveEarlier: Boolean = false,
    canMoveLater: Boolean = false,
    onMoveEarlier: (() -> Unit)? = null,
    onMoveLater: (() -> Unit)? = null,
    onClick: () -> Unit,
    onClearClick: (() -> Unit)? = null,
    onExportJsonClick: (() -> Unit)? = null,
    onMarkAllReadClick: (() -> Unit)? = null,
    isHighlighted: Boolean = false
) {
    var showMenu by remember { mutableStateOf(false) }

    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 155.dp),
        colors = CardDefaults.cardColors(containerColor = if (isHighlighted) color.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isHighlighted) 8.dp else 2.dp),
        shape = RoundedCornerShape(24.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top: icon
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(color.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    if (showMoveControls) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { onMoveEarlier?.invoke() },
                                enabled = canMoveEarlier,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBackIos, "Move Earlier", modifier = Modifier.size(16.dp), tint = if (canMoveEarlier) MaterialTheme.colorScheme.primary else Color.Gray)
                            }
                            IconButton(
                                onClick = { onMoveLater?.invoke() },
                                enabled = canMoveLater,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, "Move Later", modifier = Modifier.size(16.dp), tint = if (canMoveLater) MaterialTheme.colorScheme.primary else Color.Gray)
                            }
                        }
                    }
                }

                // Bottom: name + stats
                Column {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "$chatCount thread${if (chatCount != 1) "s" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (unreadCount > 0) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isHighlighted) Color.Red else WAGreen)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    if (unreadCount > 99) "99+ unread" else "$unreadCount unread",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // 3-dot menu (top-end)
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Default.MoreVert, "Folder options", modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    if (onClearClick != null) {
                        DropdownMenuItem(
                            text = { Text("Clear Folder") },
                            onClick = {
                                showMenu = false
                                onClearClick()
                            }
                        )
                    }
                    if (onExportJsonClick != null) {
                        DropdownMenuItem(
                            text = { Text("Export Folder (JSON)") },
                            onClick = {
                                showMenu = false
                                onExportJsonClick()
                            }
                        )
                    }
                    if (onMarkAllReadClick != null) {
                        DropdownMenuItem(
                            text = { Text("Mark All as Read") },
                            onClick = {
                                showMenu = false
                                onMarkAllReadClick()
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderScreen(folderType: String, navController: NavHostController) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    val packageNames = remember(folderType) {
        when (folderType) {
            "whatsapp" -> listOf("com.whatsapp", "com.whatsapp.w4b")
            "gmail" -> listOf("com.google.android.gm")
            "teams" -> listOf("com.microsoft.teams")
            "outlook" -> listOf("com.microsoft.office.outlook")
            "sms" -> listOf("com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging")
            "telegram" -> listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram")
            "finance" -> listOf(
                "com.rbc.mobile.android", "com.td.mbna", "com.cibc.android.mobi",
                "com.scotiabank.banking", "com.bmo.mobile", "com.interac.android.etransfer",
                "com.google.android.apps.walletnfcrel", "com.google.android.gms",
                "com.paypal.android.p2pmobile"
            )
            "facebook" -> listOf("com.facebook.orca", "com.facebook.mlite")
            "fongo" -> listOf("com.fongo.dellvoice")
            "textfree" -> listOf("com.pinger.textfree", "com.pinger.textfree.call")
            "housesigma" -> listOf("com.housesigma.android")
            else -> emptyList()
        }
    }

    val summaries by remember(folderType, packageNames) {
        when (folderType) {
            "calls" -> db.messageDao().getCallConversationSummaries()
            "blocked" -> db.messageDao().getBlockedConversationSummaries()
            "important" -> db.messageDao().getImportantConversationSummaries()
            "other" -> db.messageDao().getOtherConversationSummaries()
            else    -> db.messageDao().getConversationSummariesForPackage(packageNames)
        }
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var searchActive by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    
    // Message search results for the entire folder
    val messageSearchResults by remember(query, folderType, packageNames) {
        if (query.isBlank()) {
            kotlinx.coroutines.flow.flowOf(emptyList<MessageEntity>())
        } else {
            when (folderType) {
                "calls" -> db.messageDao().searchInCalls(query)
                "blocked" -> db.messageDao().searchInBlockedCalls(query)
                "important" -> db.messageDao().searchInImportant(query)
                "other" -> db.messageDao().searchExcludingPackages(
                    listOf(
                        "com.whatsapp", "com.whatsapp.w4b",
                        "com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging",
                        "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram",
                        "com.google.android.dialer", "com.android.phone",
                        "com.samsung.android.incallui", "com.oneplus.dialer", "com.motorola.incallui",
                        "com.google.android.gm", "com.microsoft.teams", "com.microsoft.office.outlook",
                        "com.facebook.orca", "com.facebook.mlite",
                        "com.fongo.dellvoice", "com.pinger.textfree", "com.pinger.textfree.call",
                        "com.housesigma.android"
                    ), query
                )
                else -> db.messageDao().searchInPackages(packageNames, query)
            }
        }
    }.collectAsStateWithLifecycle(initialValue = emptyList())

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
                                    "whatsapp"     -> "WhatsApp"
                                    "gmail"        -> "Gmail"
                                    "teams"        -> "Teams"
                                    "outlook"      -> "Outlook"
                                    "sms"          -> "Text Messages"
                                    "telegram"     -> "Telegram"
                                    "facebook"     -> "Facebook Messenger"
                                    "fongo"        -> "Fongo"
                                    "textfree"     -> "TextFree"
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
                        placeholder = { Text("Search chatsÃ¢â‚¬Â¦") },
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
            if (query.isNotBlank()) {
                if (messageSearchResults.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No messages found matching \"$query\"",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(messageSearchResults, key = { it.id }) { msg ->
                            MessageSearchResultRow(
                                message = msg,
                                onClick = {
                                    val safeTitle = if (msg.conversationTitle.isNullOrBlank()) "__EMPTY__" else msg.conversationTitle
                                    navController.navigate("chat/${Uri.encode(msg.packageName)}/${Uri.encode(safeTitle)}")
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 74.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            } else {
                if (summaries.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No conversations captured in this folder yet.",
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
                                        val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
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
                                            dedupeKey = "$deviceId|CLEAR_${s.conversationTitle}_$now",
                                            isReadMessage = true,
                                            deviceId = deviceId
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
                                onMarkAsReadClick = {
                                    scope.launch {
                                        db.messageDao().markAsRead(s.conversationTitle, s.packageName)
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
}

@Composable
fun ConversationRow(
    summary: ConversationSummary,
    onClick: () -> Unit,
    onClearClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onExportJsonClick: () -> Unit,
    onMarkAsReadClick: () -> Unit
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
                val isCall = summary.lastMessageType?.startsWith("CALL_") == true
                val callText = if (isCall) {
                    when (summary.lastMessageType) {
                        "CALL_MISSED", "CALL_VIDEO_MISSED" -> "Missed Call"
                        "CALL_INCOMING", "CALL_VIDEO_INCOMING" -> "Incoming Call"
                        "CALL_OUTGOING", "CALL_VIDEO_OUTGOING" -> "Outgoing Call"
                        "CALL_ONGOING", "CALL_VIDEO_ONGOING" -> "Ongoing Call"
                        "CALL_BLOCKED" -> "Blocked Call"
                        "CALL_REJECTED" -> "Rejected Call"
                        else -> "Call"
                    }
                } else {
                    summary.lastText ?: ""
                }
                
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    if (isCall) {
                        val isMissed = summary.lastMessageType?.contains("MISSED") == true
                        val isBlocked = summary.lastMessageType?.contains("BLOCKED") == true || summary.lastMessageType?.contains("REJECTED") == true
                        val callIcon = when {
                            isBlocked -> Icons.Default.Block
                            isMissed -> Icons.AutoMirrored.Filled.CallMissed
                            summary.lastMessageType?.contains("OUTGOING") == true -> Icons.AutoMirrored.Filled.CallMade
                            else -> Icons.AutoMirrored.Filled.CallReceived
                        }
                        val callColor = if (isMissed || isBlocked) Color.Red else if (summary.lastMessageType?.contains("OUTGOING") == true) Color(0xFF1E88E5) else WAGreen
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
                                text = { Text("Mark as Read") },
                                onClick = { showMenu = false; onMarkAsReadClick() }
                            )
                        }
                    }
                }
            }
        }
    }
}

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

private fun isListenerEnabled(context: android.content.Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

private fun isBatteryOptimizationIgnored(context: android.content.Context): Boolean {
    val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

@Composable
fun MessageSearchResultRow(
    message: MessageEntity,
    onClick: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault()) }
    val timeStr = dateFmt.format(Date(message.postTime))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AvatarCircle(name = message.sender ?: "Unknown", size = 50.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    message.sender ?: "Unknown",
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
            Text(
                message.messageText ?: "Media/Unknown",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}



