package com.base.vk_service.kafka.event

import java.time.Instant
import java.util.UUID

data class VkMessageSentEvent(
    val messageId: UUID,
    val conversationId: UUID,
    val peerId: Long,
    val text: String,
    val vkMessageId: Long?,
    val sentAt: Instant,
)
