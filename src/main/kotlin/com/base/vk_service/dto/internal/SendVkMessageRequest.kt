package com.base.vk_service.dto.internal

data class SendVkMessageRequest(
    val peerId: Long,
    val text: String,
    val conversationId: String? = null,
)
