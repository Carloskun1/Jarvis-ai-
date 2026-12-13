package com.dcm.jarvis.data.conversation

import com.dcm.jarvis.data.db.ConversationDao
import com.dcm.jarvis.data.db.ConversationEntity
import com.dcm.jarvis.data.db.MessageEntity
import com.dcm.jarvis.domain.ai.ChatRole
import com.dcm.jarvis.domain.ai.ChatTurn
import kotlinx.coroutines.flow.Flow

class ConversationRepository(private val dao: ConversationDao) {

    suspend fun ensureConversation(): Long {
        dao.latestConversation()?.let { return it.id }
        val now = System.currentTimeMillis()
        return dao.insertConversation(
            ConversationEntity(title = "Conversación", createdAt = now, updatedAt = now)
        )
    }

    suspend fun startNewConversation(): Long {
        val now = System.currentTimeMillis()
        return dao.insertConversation(
            ConversationEntity(title = "Conversación", createdAt = now, updatedAt = now)
        )
    }

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
        dao.observeMessages(conversationId)

    fun observeConversations(): Flow<List<ConversationEntity>> = dao.observeConversations()

    suspend fun append(
        conversationId: Long,
        role: ChatRole,
        content: String,
        imageUri: String? = null
    ): MessageEntity {
        val entity = MessageEntity(
            conversationId = conversationId,
            role = if (role == ChatRole.USER) "user" else "assistant",
            content = content,
            imageUri = imageUri,
            createdAt = System.currentTimeMillis()
        )
        val id = dao.insertMessage(entity)
        dao.bumpConversation(conversationId, entity.createdAt)
        return entity.copy(id = id)
    }

    suspend fun history(conversationId: Long, limit: Int): List<ChatTurn> {
        if (limit <= 0) return emptyList()
        return dao.recentMessages(conversationId, limit)
            .sortedBy { it.id }
            .map {
                ChatTurn(
                    role = if (it.role == "user") ChatRole.USER else ChatRole.ASSISTANT,
                    content = it.content
                )
            }
    }

    suspend fun clearConversation(conversationId: Long) {
        dao.clearConversationMessages(conversationId)
    }

    suspend fun deleteEverything() {
        dao.deleteAllMessages()
        dao.deleteAllConversations()
    }

    suspend fun messageCount(): Int = dao.messageCount()
}
