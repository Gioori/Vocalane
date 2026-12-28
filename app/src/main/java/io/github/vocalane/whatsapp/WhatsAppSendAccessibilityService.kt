package io.github.vocalane.whatsapp

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import io.github.vocalane.R
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Presses WhatsApp's send button for the voice note Vocalane just handed over.
 * It acts only while a send job is open (at most 30 seconds) and only inside WhatsApp.
 *
 * Fragile by nature: if WhatsApp renames its buttons, update the ids and labels below.
 */
class WhatsAppSendAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var currentJobId = -1L
    private var lastClickAt = 0L
    private var sendClicks = 0
    private var pickedChat = false
    private var picks = 0
    private var searchOpened = false
    private var searchTyped = false
    private var chatOpenSince = 0L
    private var lastSeen = ""
    private var rowArea = Rect()
    private var rowStillSince = 0L
    private val shield by lazy { ScreenShield(this) { intruded("touch") } }
    private var whatsAppSeen = false

    /** WhatsApp doesn't always report its last change, so look again regularly while a job is open. */
    private val poll = object : Runnable {
        override fun run() {
            if (SendCoordinator.job?.id != currentJobId) return
            step()
            main.postDelayed(this, POLL_MS)
        }
    }

    override fun onServiceConnected() {
        SendCoordinator.relock = { main.post { performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) } }
        SendCoordinator.shield = { mode -> main.post { shield.set(mode) } }
        SendCoordinator.setAccessibilityConnected(true)
    }

    override fun onDestroy() {
        main.removeCallbacks(poll)
        SendCoordinator.relock = null
        SendCoordinator.shield = null
        shield.set(Shield.OFF)
        SendCoordinator.setAccessibilityConnected(false)
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val job = SendCoordinator.job ?: return
        if (event.packageName?.toString() != job.packageName) return
        if (job.id != currentJobId) {
            currentJobId = job.id
            lastClickAt = 0
            sendClicks = 0
            pickedChat = false
            picks = 0
            searchOpened = false
            searchTyped = false
            chatOpenSince = 0
            lastSeen = ""
            rowArea = Rect()
            whatsAppSeen = false
            main.removeCallbacks(poll)
            main.postDelayed(poll, POLL_MS)
        }
        step()
    }

    private fun step() {
        val job = SendCoordinator.job ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - job.startedAtMs > SendCoordinator.TIMEOUT_MS || now - lastClickAt < CLICK_GAP_MS) return
        val pkg = job.packageName
        val root = whatsAppRoot(pkg)
        if (job.unlocked && sendClicks == 0) {
            val front = rootInActiveWindow?.packageName?.toString()
            if (front == pkg) whatsAppSeen = true
            else if (whatsAppSeen && front != null && front != packageName && front != SYSTEM_UI) return intruded("left WhatsApp")
        }
        if (root == null) {
            // WhatsApp closed itself after its send button was pressed.
            if (sendClicks > 0 && now - lastClickAt >= CONFIRM_DELAY_MS) done(job.id)
            return
        }

        // In an open chat the send button belongs to a text the user was writing: never press it.
        val send = if (hasAny(root, pkg, CHAT_ONLY_IDS)) null else findSendButton(root, pkg)
        if (send != null) {
            debug("send button ${send.viewIdResourceName}")
            chatOpenSince = 0
            // Last check before a private voice note leaves: the chat ticked must be the one asked for.
            val recipient = if (picks > 0) recipient(root, pkg) else null
            if (recipient != null && !WhatsAppIds.sameChatName(recipient, job.chatName)) {
                debug("wrong recipient")
                SendCoordinator.fail(job.id, getString(R.string.send_unconfirmed))
                return
            }
            if (job.dryRun) return done(job.id)
            if (click(send)) {
                lastClickAt = now
                sendClicks++
            }
            return
        }
        val confirm = findShareConfirmation(root, job)
        if (confirm != null) {
            debug("share confirmation")
            if (job.dryRun) return done(job.id)
            if (click(confirm)) {
                lastClickAt = now
                sendClicks++
            }
            return
        }
        val row = findChatRow(root, pkg, job.chatName)
        val picker = row != null || hasAny(root, pkg, PICKER_ROW_IDS)
        val seen = "row=${row != null} chosen=${row?.let(::isChosen)} picker=$picker picks=$picks " +
            "searched=$searchTyped sent=$sendClicks window=${root.className}"
        if (seen != lastSeen) debug(seen)
        lastSeen = seen
        if (sendClicks > 0) {
            if (!picker && now - lastClickAt >= CONFIRM_DELAY_MS) done(job.id)
            return
        }
        // With the chat id WhatsApp usually sends the voice note straight away and just opens the chat.
        if (!picker && (job.direct || pickedChat) && isConversationOpen(root, pkg)) {
            if (chatOpenSince == 0L) chatOpenSince = now
            else if (now - chatOpenSince >= CONFIRM_DELAY_MS) done(job.id)
            return
        }
        chatOpenSince = 0
        // "Forward to": also shown when WhatsApp ignores the chat id.
        if (pickedChat) {
            // Tap again only if the first tap was lost: a second one on a chosen row would undo the choice.
            val lost = row != null && !isChosen(row) && now - lastClickAt >= PICK_RETRY_MS
            if (!lost || picks >= MAX_PICKS) return
        }
        when {
            row != null && isChosen(row) -> pickedChat = true // already ticked: a tap would undo it
            // The list moves while the screen turns or loads: a tap then may land on another chat.
            row != null -> if (isStill(row, now) && choose(row)) {
                picks++
                debug("chat picked")
                lastClickAt = now
                pickedChat = true
            }
            !searchOpened -> if (picker) findSearchButton(root, pkg)?.let {
                debug("chat not visible: searching")
                if (click(it)) {
                    lastClickAt = now
                    searchOpened = true
                }
            }
            !searchTyped -> findSearchField(root)?.let {
                val text = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, WhatsAppIds.searchText(job.chatName))
                }
                if (it.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text)) {
                    lastClickAt = now
                    searchTyped = true
                }
            }
        }
    }

    private fun done(jobId: Long) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        SendCoordinator.succeed(jobId) // locks the phone again if Vocalane unlocked it
    }

    /** WhatsApp's window even when the car display, not the phone, has the active one. */
    private fun whatsAppRoot(pkg: String): AccessibilityNodeInfo? {
        rootInActiveWindow?.takeIf { it.packageName?.toString() == pkg }?.let { return it }
        return windows.asSequence().mapNotNull { it.root }.firstOrNull { it.packageName?.toString() == pkg }
    }

    private fun hasAny(root: AccessibilityNodeInfo, pkg: String, ids: List<String>) =
        ids.any { id -> root.findAccessibilityNodeInfosByViewId("$pkg:id/$id").any { it.isVisibleToUser } }

    private fun findSearchButton(root: AccessibilityNodeInfo, pkg: String): AccessibilityNodeInfo? =
        SEARCH_IDS.firstNotNullOfOrNull { id ->
            root.findAccessibilityNodeInfosByViewId("$pkg:id/$id").firstOrNull { it.isVisibleToUser }
        } ?: SEARCH_LABELS.firstNotNullOfOrNull { label ->
            root.findAccessibilityNodeInfosByText(label).firstOrNull {
                it.isVisibleToUser && (it.contentDescription ?: it.text)?.toString()?.startsWith(label, true) == true
            }
        }

    private fun findSearchField(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) node.getChild(i)?.let(::findSearchField)?.let { return it }
        return null
    }

    private fun debug(message: String) = SendLog.add("#$currentJobId $message")

    private fun findSendButton(root: AccessibilityNodeInfo, pkg: String): AccessibilityNodeInfo? {
        for (id in SEND_IDS) {
            root.findAccessibilityNodeInfosByViewId("$pkg:id/$id")
                .firstOrNull { it.isVisibleToUser && it.isEnabled }
                ?.let { return it }
        }
        // Dialog "Send to …?" uses the platform button with a localized label.
        for (label in SEND_LABELS) {
            root.findAccessibilityNodeInfosByText(label)
                .firstOrNull { node ->
                    node.isVisibleToUser && node.isEnabled &&
                        (node.text?.toString()?.trim()?.equals(label, ignoreCase = true) == true ||
                            node.contentDescription?.toString()?.trim()?.equals(label, ignoreCase = true) == true)
                }
                ?.let { return it }
        }
        return null
    }

    /**
     * "Share with Alex?" [Cancel] [OK]: WhatsApp asks it when it gets the id of a one-to-one chat
     * (seen in version 2.26.49). Without an id of ours the question must name the chat.
     */
    private fun findShareConfirmation(root: AccessibilityNodeInfo, job: SendJob): AccessibilityNodeInfo? {
        fun find(id: String) = listOf("android", job.packageName).firstNotNullOfOrNull { owner ->
            root.findAccessibilityNodeInfosByViewId("$owner:id/$id").firstOrNull { it.isVisibleToUser }
        }
        val ok = find("button1")?.takeIf { it.isEnabled } ?: return null
        if (find("button2") == null) return null // a plain notice or an error, not a question
        val question = find("message")?.text?.toString() ?: return null
        return ok.takeIf { WhatsAppIds.isShareQuestion(question, job.chatName, job.direct) }
    }

    /** The name WhatsApp shows next to its send button, null when it isn't there or is cut. */
    private fun recipient(root: AccessibilityNodeInfo, pkg: String): String? =
        root.findAccessibilityNodeInfosByViewId("$pkg:id/recipients").firstOrNull { it.isVisibleToUser }
            ?.text?.toString()?.takeUnless { it.isBlank() || it.endsWith("…") }

    private fun isConversationOpen(root: AccessibilityNodeInfo, pkg: String) = hasAny(root, pkg, CONVERSATION_IDS)

    private fun findChatRow(root: AccessibilityNodeInfo, pkg: String, chatName: String): AccessibilityNodeInfo? {
        for (id in PICKER_ROW_IDS) {
            root.findAccessibilityNodeInfosByViewId("$pkg:id/$id")
                .firstOrNull {
                    // Long names are cut with "…" in the text but whole in the description.
                    it.isVisibleToUser && (WhatsAppIds.sameChatName(it.text?.toString(), chatName) ||
                        WhatsAppIds.sameChatName(it.contentDescription?.toString(), chatName))
                }
                ?.let { return it }
        }
        return null
    }

    private fun isStill(row: AccessibilityNodeInfo, now: Long): Boolean {
        val area = Rect().also(row::getBoundsInScreen)
        if (area != rowArea) {
            rowArea = area
            rowStillSince = now
        }
        return now - rowStillSince >= STILL_MS
    }

    /** Somebody touched the phone, or left WhatsApp, while Vocalane had it unlocked: stop and lock. */
    private fun intruded(why: String) {
        val job = SendCoordinator.job ?: return
        if (!job.unlocked) return
        debug("stopped: $why")
        performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        SendCoordinator.fail(job.id, getString(R.string.send_touched))
    }

    private fun isChosen(row: AccessibilityNodeInfo): Boolean {
        var node: AccessibilityNodeInfo? = row
        while (node != null) {
            if (node.isChecked || node.isSelected) return true
            node = node.parent
        }
        return false
    }

    /** WhatsApp's rows don't accept an accessibility click: tap them on the screen instead. */
    private fun choose(row: AccessibilityNodeInfo): Boolean {
        if (click(row)) return true
        val area = Rect().also(row::getBoundsInScreen)
        if (area.isEmpty) return false
        val point = Path().apply { moveTo(area.exactCenterX(), area.exactCenterY()) }
        val tap = GestureDescription.StrokeDescription(point, 0, TAP_MS)
        val gesture = GestureDescription.Builder().addStroke(tap).build()
        val result = object : GestureResultCallback() {
            override fun onCompleted(description: GestureDescription?) = end("completed")
            override fun onCancelled(description: GestureDescription?) = end("cancelled")
            private fun end(how: String) {
                shield.letThrough(false)
                debug("tap $how at $area")
            }
        }
        if (!shield.guarding) return dispatchGesture(gesture, result, null)
        shield.letThrough(true)
        main.postDelayed({ if (!dispatchGesture(gesture, result, null)) shield.letThrough(false) }, OPEN_MS)
        return true
    }

    private fun click(node: AccessibilityNodeInfo): Boolean {
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) target = target.parent
        return target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private companion object {
        const val CLICK_GAP_MS = 1_000L
        const val POLL_MS = 600L
        const val STILL_MS = 500L
        const val SYSTEM_UI = "com.android.systemui"
        const val OPEN_MS = 100L
        const val TAP_MS = 60L
        const val PICK_RETRY_MS = 2_500L
        const val MAX_PICKS = 3
        const val CONFIRM_DELAY_MS = 1_800L
        val SEND_IDS = listOf("send", "send_media_btn", "send_btn")
        val SEND_LABELS = listOf("Invia", "Send", "Enviar", "Senden", "Envoyer")
        val CONVERSATION_IDS = listOf("conversation_root_layout", "conversation_contact_name", "entry")
        val CHAT_ONLY_IDS = listOf("conversation_root_layout", "conversation_contact_name")
        val SEARCH_IDS = listOf("menuitem_search", "search_icon", "search_button")
        val SEARCH_LABELS = listOf("Cerca", "Search", "Buscar", "Suchen", "Suche", "Rechercher", "Pesquisar")
        val PICKER_ROW_IDS = listOf("contactpicker_row_name", "contact_name")
    }
}
