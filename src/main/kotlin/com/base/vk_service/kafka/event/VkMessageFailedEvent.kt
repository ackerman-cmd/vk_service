package com.base.vk_service.kafka.event

import java.time.Instant
import java.util.UUID

data class VkMessageFailedEvent(
    val messageId: UUID,
    val conversationId: UUID,
    val peerId: Long,
    val text: String,
    val errorMessage: String?,
    val failedAt: Instant,
)
