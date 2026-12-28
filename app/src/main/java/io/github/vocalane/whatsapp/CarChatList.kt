package io.github.vocalane.whatsapp

/** Favorites next to the recent chats: same shape on the car display, no duplicates on the phone. */
object CarChatList {
    fun matches(favorite: FavoriteContact, conversation: IncomingConversation): Boolean =
        (favorite.jid != null && favorite.jid == conversation.jid) ||
            favorite.name.equals(conversation.chatName, ignoreCase = true)

    fun asConversation(favorite: FavoriteContact, packageName: String) = IncomingConversation(
        key = "fav:${favorite.key}",
        packageName = packageName,
        chatName = favorite.name,
        receivedAt = 0L,
        jid = favorite.jid,
        isGroup = favorite.jid?.endsWith("@g.us") == true
    )
}
