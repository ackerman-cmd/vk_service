package com.base.vk_service.service

import com.base.vk_service.config.VkProperties
import com.base.vk_service.domain.OutboxEvent
import com.base.vk_service.domain.VkConversationStatus
import com.base.vk_service.domain.VkMessage
import com.base.vk_service.domain.VkMessageAttachment
import com.base.vk_service.domain.VkMessageDirection
import com.base.vk_service.domain.VkMessageStatus
import com.base.vk_service.dto.internal.SendVkMessageRequest
import com.base.vk_service.dto.internal.SentAttachmentInfo
import com.base.vk_service.dto.internal.SentVkMessageResponse
import com.base.vk_service.kafka.event.VkMessageFailedEvent
import com.base.vk_service.kafka.event.VkMessageSentEvent
import com.base.vk_service.repository.OutboxEventRepository
import com.base.vk_service.repository.VkConversationRepository
import com.base.vk_service.repository.VkMessageAttachmentRepository
import com.base.vk_service.repository.VkMessageRepository
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.core.io.ByteArrayResource
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestClient
import java.time.Instant
import java.util.UUID

@Service
class OutboundVkService(
    private val conversationRepository: VkConversationRepository,
    private val messageRepository: VkMessageRepository,
    private val attachmentRepository: VkMessageAttachmentRepository,
    private val outboxEventRepository: OutboxEventRepository,
    private val s3StorageService: S3StorageService,
    private val vkRestClient: RestClient,
    private val vkProperties: VkProperties,
    private val objectMapper: ObjectMapper,
) {
    private val log = LoggerFactory.getLogger(OutboundVkService::class.java)

    @Transactional
    fun send(request: SendVkMessageRequest): SentVkMessageResponse {
        val conversation = conversationRepository.findByPeerIdAndStatus(request.peerId, VkConversationStatus.OPEN)
            ?: throw IllegalArgumentException("No open VK conversation for peerId=${request.peerId}")

        val message = messageRepository.save(
            VkMessage(
                conversation = conversation,
                direction = VkMessageDirection.OUTBOUND,
                fromId = 0L,
                text = request.text,
                status = VkMessageStatus.SENT,
            ),
        )

        return try {
            val vkResponse = callVkMessagesSend(request.peerId, request.text, attachment = null)
            val vkMessageId = extractVkMessageId(vkResponse)
            publishSentEvent(message.id, conversation.id, request.peerId, request.text, vkMessageId)
            log.info("Sent VK message peerId={} vkMessageId={}", request.peerId, vkMessageId)
            SentVkMessageResponse(vkMessageId = vkMessageId)
        } catch (ex: Exception) {
            handleSendFailure(message, conversation.id, request.peerId, request.text, ex)
            throw ex
        }
    }

    @Transactional
    fun sendWithAttachment(
        peerId: Long,
        text: String,
        conversationId: UUID?,
        fileName: String,
        mimeType: String,
        fileBytes: ByteArray,
    ): SentVkMessageResponse {
        val conversation = conversationRepository.findByPeerIdAndStatus(peerId, VkConversationStatus.OPEN)
            ?: throw IllegalArgumentException("No open VK conversation for peerId=$peerId")

        val message = messageRepository.save(
            VkMessage(
                conversation = conversation,
                direction = VkMessageDirection.OUTBOUND,
                fromId = 0L,
                text = text,
                status = VkMessageStatus.SENT,
            ),
        )

        return try {
            // 1. Upload file to S3 for storage
            val attachmentType = if (mimeType.startsWith("image/")) "photo" else "doc"
            val s3Key = "outbound/${conversation.id}/${message.id}/$fileName"
            val s3Url = s3StorageService.upload(s3Key, fileBytes, mimeType)

            // 2. Upload to VK and get attachment string
            val vkAttachmentStr = uploadFileToVk(peerId, fileName, mimeType, fileBytes)

            // 3. Save attachment record
            attachmentRepository.save(
                VkMessageAttachment(
                    message = message,
                    attachmentType = attachmentType,
                    fileName = fileName,
                    mimeType = mimeType,
                    s3Key = s3Key,
                    s3Url = s3Url,
                    fileSize = fileBytes.size.toLong(),
                ),
            )

            // 4. Send VK message with attachment
            val vkResponse = callVkMessagesSend(peerId, text, attachment = vkAttachmentStr)
            val vkMessageId = extractVkMessageId(vkResponse)
            publishSentEvent(message.id, conversation.id, peerId, text, vkMessageId)
            log.info("Sent VK message with attachment peerId={} vkMessageId={} file={}", peerId, vkMessageId, fileName)

            SentVkMessageResponse(
                vkMessageId = vkMessageId,
                attachment = SentAttachmentInfo(
                    type = attachmentType,
                    fileName = fileName,
                    mimeType = mimeType,
                    s3Key = s3Key,
                    s3Url = s3Url,
                    fileSize = fileBytes.size.toLong(),
                ),
            )
        } catch (ex: Exception) {
            handleSendFailure(message, conversation.id, peerId, text, ex)
            throw ex
        }
    }

    // ── VK API helpers ────────────────────────────────────────────────────────

    private fun uploadFileToVk(peerId: Long, fileName: String, mimeType: String, bytes: ByteArray): String {
        return if (mimeType.startsWith("image/")) {
            uploadPhotoToVk(peerId, fileName, bytes)
        } else {
            uploadDocToVk(peerId, fileName, bytes)
        }
    }

    private fun uploadPhotoToVk(peerId: Long, fileName: String, bytes: ByteArray): String {
        // Step 1: get upload server
        val uploadServerResp = vkRestClient.get()
            .uri { b ->
                b.path("/photos.getMessagesUploadServer")
                    .queryParam("peer_id", peerId)
                    .queryParam("access_token", vkProperties.api.key)
                    .queryParam("v", vkProperties.api.version)
                    .build()
            }
            .retrieve()
            .body(String::class.java) ?: throw RuntimeException("Empty response from photos.getMessagesUploadServer")

        val uploadUrl = objectMapper.readTree(uploadServerResp)
            .path("response").path("upload_url").asText()
            .takeIf { it.isNotBlank() } ?: throw RuntimeException("No upload_url in response: $uploadServerResp")

        // Step 2: upload file to VK's upload server
        val formData = LinkedMultiValueMap<String, Any>()
        formData.add("photo", object : ByteArrayResource(bytes) {
            override fun getFilename() = fileName
        })

        val uploadResp = RestClient.create().post()
            .uri(uploadUrl)
            .contentType(MediaType.MULTIPART_FORM_DATA)
            .body(formData)
            .retrieve()
            .body(String::class.java) ?: throw RuntimeException("Empty response from VK photo upload server")

        val uploadNode = objectMapper.readTree(uploadResp)
        val server = uploadNode.path("server").asText()
        val photo = uploadNode.path("photo").asText()
        val hash = uploadNode.path("hash").asText()

        // Step 3: save photo
        val saveResp = vkRestClient.get()
            .uri { b ->
                b.path("/photos.saveMessagesPhoto")
                    .queryParam("server", server)
                    .queryParam("photo", photo)
                    .queryParam("hash", hash)
                    .queryParam("access_token", vkProperties.api.key)
                    .queryParam("v", vkProperties.api.version)
                    .build()
            }
            .retrieve()
            .body(String::class.java) ?: throw RuntimeException("Empty response from photos.saveMessagesPhoto")

        val savedPhoto = objectMapper.readTree(saveResp).path("response").get(0)
            ?: throw RuntimeException("No saved photo in response: $saveResp")
        val ownerId = savedPhoto.path("owner_id").asLong()
        val id = savedPhoto.path("id").asLong()
        val accessKey = savedPhoto.path("access_key").asText("")
        return if (accessKey.isNotBlank()) "photo${ownerId}_${id}_${accessKey}" else "photo${ownerId}_${id}"
    }

    private fun uploadDocToVk(peerId: Long, fileName: String, bytes: ByteArray): String {
        // Step 1: get upload server
        // docs.getMessagesUploadServer works with group tokens (unlike docs.getUploadServer which requires user auth)
        val uploadServerResp = vkRestClient.get()
            .uri { b ->
                b.path("/docs.getMessagesUploadServer")
                    .queryParam("peer_id", peerId)
                    .queryParam("type", "doc")
                    .queryParam("access_token", vkProperties.api.key)
                    .queryParam("v", vkProperties.api.version)
                    .build()
            }
            .retrieve()
            .body(String::class.java) ?: throw RuntimeException("Empty response from docs.getMessagesUploadServer")

        val uploadUrl = objectMapper.readTree(uploadServerResp)
            .path("response").path("upload_url").asText()
            .takeIf { it.isNotBlank() } ?: throw RuntimeException("No upload_url in response: $uploadServerResp")

        // Step 2: upload file
        val formData = LinkedMultiValueMap<String, Any>()
        formData.add("file", object : ByteArrayResource(bytes) {
            override fun getFilename() = fileName
        })

        val uploadResp = RestClient.create().post()
            .uri(uploadUrl)
            .contentType(MediaType.MULTIPART_FORM_DATA)
            .body(formData)
            .retrieve()
            .body(String::class.java) ?: throw RuntimeException("Empty response from VK doc upload server")

        val file = objectMapper.readTree(uploadResp).path("file").asText()
            .takeIf { it.isNotBlank() } ?: throw RuntimeException("No 'file' in doc upload response: $uploadResp")

        // Step 3: save doc
        val saveResp = vkRestClient.get()
            .uri { b ->
                b.path("/docs.save")
                    .queryParam("file", file)
                    .queryParam("title", fileName)
                    .queryParam("access_token", vkProperties.api.key)
                    .queryParam("v", vkProperties.api.version)
                    .build()
            }
            .retrieve()
            .body(String::class.java) ?: throw RuntimeException("Empty response from docs.save")

        val docNode = objectMapper.readTree(saveResp).path("response").path("doc")
        val ownerId = docNode.path("owner_id").asLong()
        val id = docNode.path("id").asLong()
        return "doc${ownerId}_${id}"
    }

    private fun callVkMessagesSend(peerId: Long, text: String, attachment: String?): String {
        val formData = LinkedMultiValueMap<String, String>()
        formData.add("peer_id", peerId.toString())
        formData.add("message", text)
        formData.add("random_id", System.nanoTime().toString())
        formData.add("access_token", vkProperties.api.key)
        formData.add("v", vkProperties.api.version)
        if (!attachment.isNullOrBlank()) {
            formData.add("attachment", attachment)
        }

        return vkRestClient.post()
            .uri("/messages.send")
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(formData)
            .retrieve()
            .body(String::class.java)
            ?: throw RuntimeException("Empty response from VK API")
    }

    private fun extractVkMessageId(responseBody: String): Long? =
        try {
            val root = objectMapper.readTree(responseBody)
            root.path("response").asLong(0).takeIf { it > 0 }
        } catch (ex: Exception) {
            log.warn("Could not parse VK messages.send response: {}", responseBody)
            null
        }

    private fun publishSentEvent(
        messageId: UUID,
        conversationId: UUID,
        peerId: Long,
        text: String,
        vkMessageId: Long?,
    ) {
        val event = VkMessageSentEvent(
            messageId = messageId,
            conversationId = conversationId,
            peerId = peerId,
            text = text,
            vkMessageId = vkMessageId,
            sentAt = Instant.now(),
        )
        outboxEventRepository.save(
            OutboxEvent(
                aggregateType = "VkConversation",
                aggregateId = conversationId.toString(),
                eventType = TOPIC_MESSAGE_SENT,
                payloadJson = objectMapper.writeValueAsString(event),
            ),
        )
    }

    private fun handleSendFailure(
        message: VkMessage,
        conversationId: UUID,
        peerId: Long,
        text: String,
        ex: Exception,
    ) {
        message.status = VkMessageStatus.FAILED
        messageRepository.save(message)
        val event = VkMessageFailedEvent(
            messageId = message.id,
            conversationId = conversationId,
            peerId = peerId,
            text = text,
            errorMessage = ex.message,
            failedAt = Instant.now(),
        )
        outboxEventRepository.save(
            OutboxEvent(
                aggregateType = "VkConversation",
                aggregateId = conversationId.toString(),
                eventType = TOPIC_MESSAGE_FAILED,
                payloadJson = objectMapper.writeValueAsString(event),
            ),
        )
        log.error("Failed to send VK message peerId={}: {}", peerId, ex.message)
    }

    companion object {
        const val TOPIC_MESSAGE_SENT = "vk.message.sent"
        const val TOPIC_MESSAGE_FAILED = "vk.message.failed"
    }
}
