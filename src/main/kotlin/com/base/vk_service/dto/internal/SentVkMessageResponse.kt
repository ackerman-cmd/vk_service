package com.base.vk_service.dto.internal

data class SentVkMessageResponse(
    val vkMessageId: Long?,
    val attachment: SentAttachmentInfo? = null,
)

data class SentAttachmentInfo(
    val type: String,
    val fileName: String,
    val mimeType: String,
    val s3Key: String,
    val s3Url: String,
    val fileSize: Long?,
)
