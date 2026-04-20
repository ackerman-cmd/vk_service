package com.base.vk_service.controller

import com.base.vk_service.dto.internal.SendVkMessageRequest
import com.base.vk_service.dto.internal.SendVkMessageWithAttachmentRequest
import com.base.vk_service.dto.internal.SentVkMessageResponse
import com.base.vk_service.service.OutboundVkService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

@RestController
@RequestMapping("/internal/vk")
@Tag(name = "VK Internal", description = "Внутренние методы для отправки сообщений в VK (ARM → vk_service)")
class VkInternalController(
    private val outboundVkService: OutboundVkService,
) {

    @PostMapping("/send")
    @Operation(
        summary = "Отправить текстовое сообщение в VK",
        description = "Принимает peerId и текст, отправляет через VK API. Возвращает vkMessageId.",
    )
    fun send(@RequestBody request: SendVkMessageRequest): SentVkMessageResponse =
        outboundVkService.send(request)

    @PostMapping("/send-with-attachment", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    @Operation(
        summary = "Отправить сообщение с файлом в VK",
        description = "Принимает peerId, опциональный текст и файл. Загружает файл в S3 и VK API, затем отправляет сообщение.",
    )
    fun sendWithAttachment(
        @RequestPart("peerId") peerId: String,
        @RequestPart("text", required = false) text: String?,
        @RequestPart("conversationId", required = false) conversationId: String?,
        @RequestPart("file") file: MultipartFile,
    ): SentVkMessageResponse {
        val fileName = file.originalFilename ?: file.name
        val mimeType = file.contentType ?: "application/octet-stream"
        return outboundVkService.sendWithAttachment(
            peerId = peerId.toLong(),
            text = text ?: "",
            conversationId = conversationId?.let { java.util.UUID.fromString(it) },
            fileName = fileName,
            mimeType = mimeType,
            fileBytes = file.bytes,
        )
    }
}
