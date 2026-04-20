package com.base.vk_service.kafka.event

import java.time.Instant
import java.util.UUID

data class VkMessageReceivedEvent(
    val messageId: UUID,
    val conversationId: UUID,
    val peerId: Long,
    val fromId: Long,
    val text: String,
    val vkMessageId: Long?,
    val isNewConversation: Boolean,
    val receivedAt: Instant,
    val attachments: List<VkAttachmentInfo> = emptyList(),
)

data class VkAttachmentInfo(
    val attachmentId: UUID,
    val type: String,
    val fileName: String,
    val mimeType: String,
    val s3Key: String,
    val s3Url: String,
    val fileSize: Long?,
)
