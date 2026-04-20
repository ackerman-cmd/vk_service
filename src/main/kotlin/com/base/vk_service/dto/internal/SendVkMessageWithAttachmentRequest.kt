package com.base.vk_service.dto.internal

import java.util.UUID

data class SendVkMessageWithAttachmentRequest(
    val peerId: Long,
    val text: String = "",
    val conversationId: UUID? = null,
)
