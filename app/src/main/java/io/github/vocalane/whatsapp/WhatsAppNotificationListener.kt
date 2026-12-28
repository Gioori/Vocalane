package io.github.vocalane.whatsapp

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import io.github.vocalane.data.Consent

/**
 * Reads incoming WhatsApp notifications so the car screen can list the chats to reply to.
 * Only the chat's name, id and time are kept: the message itself is neither stored nor shown.
 */
class WhatsAppNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        ConversationStore.setListenerConnected(true)
        try {
            activeNotifications?.forEach(::handle)
        } catch (_: SecurityException) {
            // The user revoked access while we were connecting.
        }
    }

    override fun onListenerDisconnected() {
        ConversationStore.setListenerConnected(false)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn)

    private fun handle(sbn: StatusBarNotification) {
        if (!Consent.accepted.value) return
        if (sbn.packageName !in WhatsAppIds.PACKAGES) return
        parse(sbn)?.let(ConversationStore::upsert)
    }

    private fun parse(sbn: StatusBarNotification): IncomingConversation? {
        val notification = sbn.notification
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        // Only chat notifications use MessagingStyle; backups, calls and "checking for messages" don't.
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
            ?: return null
        val ownKey = style.user.key
        val ownName = style.user.name?.toString()
        val last = style.messages.lastOrNull { message ->
            val person = message.person
            person != null && (ownKey == null || person.key != ownKey) && person.name?.toString() != ownName
        } ?: style.messages.lastOrNull() ?: return null
        if (last.text.isNullOrBlank()) return null
        val sender = last.person?.name?.toString()
        val isGroup = style.isGroupConversation
        val extras = notification.extras
        val rawTitle = (if (isGroup) style.conversationTitle else null)?.toString()
            ?: sender
            ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: return null
        val chatName = WhatsAppIds.cleanTitle(rawTitle)
        val jid = WhatsAppIds.jidFrom(
            listOf(notification.shortcutId, sbn.tag, last.person?.key, last.person?.uri),
            isGroup
        )
        return IncomingConversation(
            key = jid ?: "${sbn.packageName}:$chatName",
            packageName = sbn.packageName,
            chatName = chatName,
            receivedAt = if (last.timestamp > 0) last.timestamp else sbn.postTime,
            jid = jid,
            isGroup = isGroup
        )
    }
}
