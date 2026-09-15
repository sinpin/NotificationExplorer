import re

with open(r'd:\Dev\NotificationExplorer\app\src\main\java\com\example\notificationexplorer\MainActivity.kt', 'r', encoding='utf-8') as f:
    content = f.read()

# 1. Add DB migration to onCreate
migration_code = '''                db.messageDao().cleanupDuplicateCalls()
                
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
                }'''
content = content.replace('                db.messageDao().cleanupDuplicateCalls()', migration_code)

# 2. Add onMarkAllReadClick to FolderItemData
content = content.replace(
    'val onExportJsonClick: (() -> Unit)? = null\n)',
    'val onExportJsonClick: (() -> Unit)? = null,\n    val onMarkAllReadClick: (() -> Unit)? = null\n)'
)

# 3. Add onMarkAllReadClick to FolderCard parameter list and DropdownMenu
content = content.replace(
    'onExportJsonClick: (() -> Unit)? = null,\n    isHighlighted: Boolean = false',
    'onExportJsonClick: (() -> Unit)? = null,\n    onMarkAllReadClick: (() -> Unit)? = null,\n    isHighlighted: Boolean = false'
)

folder_card_menu = '''                    if (onExportJsonClick != null) {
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
                    }'''
content = content.replace(
    '''                    if (onExportJsonClick != null) {
                        DropdownMenuItem(
                            text = { Text("Export Folder (JSON)") },
                            onClick = {
                                showMenu = false
                                onExportJsonClick()
                            }
                        )
                    }''', folder_card_menu
)

# 4. Add onMarkAsReadClick to ConversationRow parameter list and DropdownMenu
content = content.replace(
    '    onDeleteClick: () -> Unit,\n    onExportJsonClick: () -> Unit\n) {',
    '    onDeleteClick: () -> Unit,\n    onExportJsonClick: () -> Unit,\n    onMarkAsReadClick: () -> Unit\n) {'
)

conv_row_menu = '''                            DropdownMenuItem(
                                text = { Text("Export as JSON") },
                                onClick = { showMenu = false; onExportJsonClick() }
                            )
                            DropdownMenuItem(
                                text = { Text("Mark as Read") },
                                onClick = { showMenu = false; onMarkAsReadClick() }
                            )'''
content = content.replace(
    '''                            DropdownMenuItem(
                                text = { Text("Export as JSON") },
                                onClick = { showMenu = false; onExportJsonClick() }
                            )''', conv_row_menu
)

# 5. Add onMarkAsReadClick mapping in FolderScreen
folder_screen_mapping = '''                                onExportJsonClick = {
                                    scope.launch {
                                        val msgs = db.messageDao().getMessagesForConversation(s.conversationTitle, s.packageName).first()
                                        ExportUtils.exportChatAsJson(context, s.conversationTitle ?: "Unknown", msgs)
                                    }
                                },
                                onMarkAsReadClick = {
                                    scope.launch {
                                        db.messageDao().markAsRead(s.conversationTitle, s.packageName)
                                    }
                                }'''
content = content.replace(
    '''                                onExportJsonClick = {
                                    scope.launch {
                                        val msgs = db.messageDao().getMessagesForConversation(s.conversationTitle, s.packageName).first()
                                        ExportUtils.exportChatAsJson(context, s.conversationTitle ?: "Unknown", msgs)
                                    }
                                }''', folder_screen_mapping
)

# 6. Add onMarkAllReadClick mapped in FolderCard instantiation (inside LazyVerticalGrid items)
content = content.replace(
    '                        onExportJsonClick = folder.onExportJsonClick\n                    )',
    '                        onExportJsonClick = folder.onExportJsonClick,\n                        onMarkAllReadClick = folder.onMarkAllReadClick\n                    )'
)

content = content.replace(
    '                            onClearClick = null\n                        )',
    '                            onClearClick = null,\n                            onMarkAllReadClick = { scope.launch { db.messageDao().markImportantAsRead() } }\n                        )'
)

# 7. Add onMarkAllReadClick for each folder in allFolders list
content = content.replace(
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.whatsapp", "com.whatsapp.w4b")).first(); ExportUtils.exportFolderAsJson(context, "WhatsApp", msgs) } }\n        ))',
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.whatsapp", "com.whatsapp.w4b")).first(); ExportUtils.exportFolderAsJson(context, "WhatsApp", msgs) } },\n            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.whatsapp", "com.whatsapp.w4b")) } }\n        ))'
)

content = content.replace(
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.google.android.gm")).first(); ExportUtils.exportFolderAsJson(context, "Gmail", msgs) } }\n        ))',
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.google.android.gm")).first(); ExportUtils.exportFolderAsJson(context, "Gmail", msgs) } },\n            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.google.android.gm")) } }\n        ))'
)

content = content.replace(
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.microsoft.teams")).first(); ExportUtils.exportFolderAsJson(context, "Teams", msgs) } }\n        ))',
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.microsoft.teams")).first(); ExportUtils.exportFolderAsJson(context, "Teams", msgs) } },\n            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.microsoft.teams")) } }\n        ))'
)

content = content.replace(
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.microsoft.office.outlook")).first(); ExportUtils.exportFolderAsJson(context, "Outlook", msgs) } }\n        ))',
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.microsoft.office.outlook")).first(); ExportUtils.exportFolderAsJson(context, "Outlook", msgs) } },\n            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.microsoft.office.outlook")) } }\n        ))'
)

content = content.replace(
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging")).first(); ExportUtils.exportFolderAsJson(context, "Text Messages", msgs) } }\n        ))',
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging")).first(); ExportUtils.exportFolderAsJson(context, "Text Messages", msgs) } },\n            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging")) } }\n        ))'
)

content = content.replace(
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus")).first(); ExportUtils.exportFolderAsJson(context, "Telegram", msgs) } }\n        ))',
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus")).first(); ExportUtils.exportFolderAsJson(context, "Telegram", msgs) } },\n            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus")) } }\n        ))'
)

content = content.replace(
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.facebook.orca", "com.facebook.mlite")).first(); ExportUtils.exportFolderAsJson(context, "Facebook Messenger", msgs) } }\n        ))',
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.facebook.orca", "com.facebook.mlite")).first(); ExportUtils.exportFolderAsJson(context, "Facebook Messenger", msgs) } },\n            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.facebook.orca", "com.facebook.mlite")) } }\n        ))'
)

content = content.replace(
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.fongo.dellvoice")).first(); ExportUtils.exportFolderAsJson(context, "Fongo", msgs) } }\n        ))',
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.fongo.dellvoice")).first(); ExportUtils.exportFolderAsJson(context, "Fongo", msgs) } },\n            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.fongo.dellvoice")) } }\n        ))'
)

content = content.replace(
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.pinger.textfree", "com.pinger.textfree.call")).first(); ExportUtils.exportFolderAsJson(context, "TextFree", msgs) } }\n        ))',
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.pinger.textfree", "com.pinger.textfree.call")).first(); ExportUtils.exportFolderAsJson(context, "TextFree", msgs) } },\n            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.pinger.textfree", "com.pinger.textfree.call")) } }\n        ))'
)

content = content.replace(
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getAllCalls().first(); ExportUtils.exportFolderAsJson(context, "Calls", msgs) } }\n        ))',
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getAllCalls().first(); ExportUtils.exportFolderAsJson(context, "Calls", msgs) } },\n            onMarkAllReadClick = { scope.launch { db.messageDao().markAllCallsAsRead() } }\n        ))'
)

content = content.replace(
    'onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { db.messageDao().clearBlockedCalls() } }\n        ))',
    'onClearClick = { scope.launch(kotlinx.coroutines.Dispatchers.IO) { db.messageDao().clearBlockedCalls() } },\n            onMarkAllReadClick = { scope.launch { db.messageDao().markAllBlockedCallsAsRead() } }\n        ))'
)

content = content.replace(
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.housesigma.android")).first(); ExportUtils.exportFolderAsJson(context, "HouseSigma", msgs) } }\n        ))',
    'onExportJsonClick = { scope.launch { val msgs = db.messageDao().getMessagesForPackages(listOf("com.housesigma.android")).first(); ExportUtils.exportFolderAsJson(context, "HouseSigma", msgs) } },\n            onMarkAllReadClick = { scope.launch { db.messageDao().markFolderAsRead(listOf("com.housesigma.android")) } }\n        ))'
)

content = content.replace(
    'onExportJsonClick = { scope.launch { val knownPackages = listOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging", "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "com.google.android.dialer", "com.android.phone", "com.samsung.android.incallui", "com.oneplus.dialer", "com.motorola.incallui", "com.google.android.gm", "com.microsoft.teams", "com.facebook.orca", "com.facebook.mlite", "com.fongo.dellvoice", "com.pinger.textfree", "com.pinger.textfree.call", "com.housesigma.android"); val msgs = db.messageDao().getMessagesExcludingPackages(knownPackages).first(); ExportUtils.exportFolderAsJson(context, "Other Apps", msgs) } }\n        ))',
    'onExportJsonClick = { scope.launch { val knownPackages = listOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging", "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "com.google.android.dialer", "com.android.phone", "com.samsung.android.incallui", "com.oneplus.dialer", "com.motorola.incallui", "com.google.android.gm", "com.microsoft.teams", "com.facebook.orca", "com.facebook.mlite", "com.fongo.dellvoice", "com.pinger.textfree", "com.pinger.textfree.call", "com.housesigma.android"); val msgs = db.messageDao().getMessagesExcludingPackages(knownPackages).first(); ExportUtils.exportFolderAsJson(context, "Other Apps", msgs) } },\n            onMarkAllReadClick = { scope.launch { val knownPackages = listOf("com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging", "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "com.google.android.dialer", "com.android.phone", "com.samsung.android.incallui", "com.oneplus.dialer", "com.motorola.incallui", "com.google.android.gm", "com.microsoft.teams", "com.facebook.orca", "com.facebook.mlite", "com.fongo.dellvoice", "com.pinger.textfree", "com.pinger.textfree.call", "com.housesigma.android"); db.messageDao().markOtherFolderAsRead(knownPackages) } }\n        ))'
)

with open(r'd:\Dev\NotificationExplorer\app\src\main\java\com\example\notificationexplorer\MainActivity.kt', 'w', encoding='utf-8') as f:
    f.write(content)
