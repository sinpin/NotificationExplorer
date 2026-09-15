# convert_backup.ps1
# Converts old Export_All_Chats.json → NotificationExplorer_Backup.json (BackupManager format)

param(
    [string]$InputFile  = "d:\Dev\NotificationExplorer\Export_All_Chats.json",
    [string]$OutputFile = "d:\Dev\NotificationExplorer\NotificationExplorer_Backup.json"
)

Write-Host "Reading $InputFile ..." -ForegroundColor Cyan
$raw = Get-Content $InputFile -Raw -Encoding UTF8
$old = $raw | ConvertFrom-Json

# ── Package-name heuristics ───────────────────────────────────────────────────
# Map well-known conversation titles to their package names.
# Everything else falls back to "com.legacy.import".
$packageMap = @{
    "Fongo Mobile"        = "com.fongo.dellvoice"
    "TextFree"            = "com.pinger.textfree"
    "WhatsApp"            = "com.whatsapp"
    "Gmail"               = "com.google.android.gm"
    "Outlook"             = "com.microsoft.office.outlook"
    "Microsoft Teams"     = "com.microsoft.teams"
    "Messenger"           = "com.facebook.orca"
    "SMS"                 = "com.google.android.apps.messaging"
    "RBC"                 = "com.rbc.mobile.android"
    "TD"                  = "com.td.mbna"
    "CIBC"                = "com.cibc.android.mobi"
    "Scotiabank"          = "com.scotiabank.banking"
    "BMO"                 = "com.bmo.mobile"
    "Interac"             = "com.interac.android.etransfer"
    "Google Pay"          = "com.google.android.apps.walletnfcrel"
    "PayPal"              = "com.paypal.android.p2pmobile"
    "HouseSigma"          = "com.housesigma.android"
    "Telegram"            = "org.telegram.messenger"
}

function Get-PackageName([string]$title) {
    foreach ($key in $packageMap.Keys) {
        if ($title -like "*$key*") { return $packageMap[$key] }
    }
    return "com.legacy.import"
}

# ── Convert ───────────────────────────────────────────────────────────────────
Write-Host "Converting $($old.totalThreads) threads / $($old.totalMessages) messages ..." -ForegroundColor Cyan

$messages = [System.Collections.Generic.List[object]]::new()
$idCounter = 1

foreach ($thread in $old.threads) {
    $pkg     = Get-PackageName $thread.chatTitle
    $title   = if ($thread.chatTitle -and $thread.chatTitle -ne "Unknown") { $thread.chatTitle } else { "Imported" }

    foreach ($msg in $thread.messages) {
        $ts        = if ($msg.timestamp) { [long]$msg.timestamp } else { [long]$msg.postTime }
        $pt        = if ($msg.postTime)  { [long]$msg.postTime  } else { $ts }
        $sender    = if ($msg.sender)    { $msg.sender } else { $null }
        $text      = if ($msg.messageText) { $msg.messageText } else { $null }
        # Build a deterministic dedupeKey so re-imports don't duplicate rows
        $dedupeKey = "IMPORT_${title}_${sender}_${ts}" -replace '[^a-zA-Z0-9_\-]', '_'

        $messages.Add([PSCustomObject]@{
            id                   = 0            # Room will auto-assign
            packageName          = $pkg
            conversationTitle    = $title
            sender               = $sender
            messageText          = $text
            messageType          = "TEXT"
            mediaPath            = $null
            timestamp            = $ts
            notificationKey      = $null
            postTime             = $pt
            dedupeKey            = $dedupeKey
            deletionDetected     = $false
            isFromMe             = $false
            isSticker            = $false
            senderPhone          = $null
            appVariant           = "IMPORT"
            rawNotificationExtras = $null
            replyToSender        = $null
            replyToText          = $null
            reactions            = $null
            isReadMessage        = $false
            isReadCall           = $false
            deviceId             = $null
        })
        $idCounter++
    }
}

# Deduplicate by dedupeKey (keep first occurrence)
Write-Host "Deduplicating ..." -ForegroundColor Cyan
$seen  = [System.Collections.Generic.HashSet[string]]::new()
$deduped = [System.Collections.Generic.List[object]]::new()
foreach ($m in $messages) {
    if ($seen.Add($m.dedupeKey)) {
        $deduped.Add($m)
    }
}
Write-Host "  $($messages.Count) raw → $($deduped.Count) after dedup" -ForegroundColor Gray

# ── Build BackupData wrapper ───────────────────────────────────────────────────
$backup = [PSCustomObject]@{
    version  = 1
    settings = [PSCustomObject]@{}   # empty settings — won't overwrite existing prefs
    messages = $deduped
}

Write-Host "Writing $OutputFile ..." -ForegroundColor Cyan
$backup | ConvertTo-Json -Depth 10 -Compress | Out-File $OutputFile -Encoding UTF8
$sizeMB = [math]::Round((Get-Item $OutputFile).Length / 1MB, 2)
Write-Host "Done!  $($deduped.Count) messages → $OutputFile  ($sizeMB MB)" -ForegroundColor Green
