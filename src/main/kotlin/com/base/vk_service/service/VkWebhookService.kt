package com.base.vk_service.service

import com.base.vk_service.domain.OutboxEvent
import com.base.vk_service.domain.VkConversation
import com.base.vk_service.domain.VkConversationStatus
import com.base.vk_service.domain.VkMessage
import com.base.vk_service.domain.VkMessageAttachment
import com.base.vk_service.domain.VkMessageDirection
import com.base.vk_service.domain.VkMessageStatus
import com.base.vk_service.dto.vk.VkAttachmentObject
import com.base.vk_service.dto.vk.VkMessageObject
import com.base.vk_service.kafka.event.VkAttachmentInfo
import com.base.vk_service.kafka.event.VkMessageReceivedEvent
import com.base.vk_service.repository.OutboxEventRepository
import com.base.vk_service.repository.VkConversationRepository
import com.base.vk_service.repository.VkMessageAttachmentRepository
import com.base.vk_service.repository.VkMessageRepository
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
class VkWebhookService(
    private val conversationRepository: VkConversationRepository,
    private val messageRepository: VkMessageRepository,
    private val attachmentRepository: VkMessageAttachmentRepository,
    private val outboxEventRepository: OutboxEventRepository,
    private val s3StorageService: S3StorageService,
    private val objectMapper: ObjectMapper,
) {
    private val log = LoggerFactory.getLogger(VkWebhookService::class.java)

    @Transactional
    fun handleMessageNew(msg: VkMessageObject) {
        log.info(
            "Incoming VK message peerId={} fromId={} vkMsgId={} attachments={}",
            msg.peerId, msg.fromId, msg.id, msg.attachments.size,
        )

        val existing = conversationRepository.findByPeerIdAndStatus(msg.peerId, VkConversationStatus.OPEN)
        val isNew = existing == null
        val conversation = existing ?: conversationRepository.save(
            VkConversation(peerId = msg.peerId),
        )

        val message = messageRepository.save(
            VkMessage(
                conversation = conversation,
                direction = VkMessageDirection.INBOUND,
                vkMessageId = msg.id,
                fromId = msg.fromId,
                text = msg.text,
                status = VkMessageStatus.RECEIVED,
            ),
        )

        val attachmentInfos = processInboundAttachments(msg.attachments, message, conversation.id)

        val event = VkMessageReceivedEvent(
            messageId = message.id,
            conversationId = conversation.id,
            peerId = msg.peerId,
            fromId = msg.fromId,
            text = msg.text,
            vkMessageId = msg.id,
            isNewConversation = isNew,
            receivedAt = Instant.now(),
            attachments = attachmentInfos,
        )

        outboxEventRepository.save(
            OutboxEvent(
                aggregateType = "VkConversation",
                aggregateId = conversation.id.toString(),
                eventType = TOPIC_MESSAGE_RECEIVED,
                payloadJson = objectMapper.writeValueAsString(event),
            ),
        )

        log.info(
            "Saved VK message messageId={} conversationId={} isNew={} attachments={}",
            message.id, conversation.id, isNew, attachmentInfos.size,
        )
    }

    private fun processInboundAttachments(
        attachments: List<VkAttachmentObject>,
        message: VkMessage,
        conversationId: UUID,
    ): List<VkAttachmentInfo> {
        val result = mutableListOf<VkAttachmentInfo>()
        for (att in attachments) {
            try {
                val info = downloadAndStoreAttachment(att, message, conversationId)
                if (info != null) result.add(info)
            } catch (ex: Exception) {
                log.warn("Failed to process inbound attachment type={}: {}", att.type, ex.message)
            }
        }
        return result
    }

    private fun downloadAndStoreAttachment(
        att: VkAttachmentObject,
        message: VkMessage,
        conversationId: UUID,
    ): VkAttachmentInfo? {
        return when (att.type) {
            "photo" -> {
                val photo = att.photo ?: return null
                val url = photo.bestUrl().takeIf { it.isNotBlank() } ?: return null
                val bytes = s3StorageService.downloadFromUrl(url)
                val fileName = "photo_${photo.id}.jpg"
                val s3Key = "inbound/$conversationId/${message.id}/$fileName"
                val s3Url = s3StorageService.upload(s3Key, bytes, "image/jpeg")
                val entity = attachmentRepository.save(
                    VkMessageAttachment(
                        message = message,
                        attachmentType = "photo",
                        fileName = fileName,
                        mimeType = "image/jpeg",
                        s3Key = s3Key,
                        s3Url = s3Url,
                        originalUrl = url,
                        fileSize = bytes.size.toLong(),
                    ),
                )
                VkAttachmentInfo(
                    attachmentId = entity.id,
                    type = "photo",
                    fileName = fileName,
                    mimeType = "image/jpeg",
                    s3Key = s3Key,
                    s3Url = s3Url,
                    fileSize = bytes.size.toLong(),
                )
            }
            "doc" -> {
                val doc = att.doc ?: return null
                val url = doc.url.takeIf { it.isNotBlank() } ?: return null
                val bytes = s3StorageService.downloadFromUrl(url)
                val fileName = doc.title.ifBlank { "doc_${doc.id}.${doc.ext}" }
                val mimeType = mimeTypeFromExt(doc.ext)
                val s3Key = "inbound/$conversationId/${message.id}/$fileName"
                val s3Url = s3StorageService.upload(s3Key, bytes, mimeType)
                val entity = attachmentRepository.save(
                    VkMessageAttachment(
                        message = message,
                        attachmentType = "doc",
                        fileName = fileName,
                        mimeType = mimeType,
                        s3Key = s3Key,
                        s3Url = s3Url,
                        originalUrl = url,
                        fileSize = bytes.size.toLong(),
                    ),
                )
                VkAttachmentInfo(
                    attachmentId = entity.id,
                    type = "doc",
                    fileName = fileName,
                    mimeType = mimeType,
                    s3Key = s3Key,
                    s3Url = s3Url,
                    fileSize = bytes.size.toLong(),
                )
            }
            "audio_message" -> {
                val audio = att.audioMessage ?: return null
                val url = audio.linkMp3.takeIf { it.isNotBlank() } ?: audio.linkOgg
                if (url.isBlank()) return null
                val bytes = s3StorageService.downloadFromUrl(url)
                val ext = if (audio.linkMp3.isNotBlank()) "mp3" else "ogg"
                val fileName = "voice_${audio.id}.$ext"
                val mimeType = if (ext == "mp3") "audio/mpeg" else "audio/ogg"
                val s3Key = "inbound/$conversationId/${message.id}/$fileName"
                val s3Url = s3StorageService.upload(s3Key, bytes, mimeType)
                val entity = attachmentRepository.save(
                    VkMessageAttachment(
                        message = message,
                        attachmentType = "audio_message",
                        fileName = fileName,
                        mimeType = mimeType,
                        s3Key = s3Key,
                        s3Url = s3Url,
                        originalUrl = url,
                        fileSize = bytes.size.toLong(),
                    ),
                )
                VkAttachmentInfo(
                    attachmentId = entity.id,
                    type = "audio_message",
                    fileName = fileName,
                    mimeType = mimeType,
                    s3Key = s3Key,
                    s3Url = s3Url,
                    fileSize = bytes.size.toLong(),
                )
            }
            else -> {
                log.debug("Unsupported VK attachment type: {}", att.type)
                null
            }
        }
    }

    private fun mimeTypeFromExt(ext: String): String = when (ext.lowercase()) {
        "pdf" -> "application/pdf"
        "doc", "docx" -> "application/msword"
        "xls", "xlsx" -> "application/vnd.ms-excel"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "mp4" -> "video/mp4"
        "zip" -> "application/zip"
        "txt" -> "text/plain"
        else -> "application/octet-stream"
    }

    companion object {
        const val TOPIC_MESSAGE_RECEIVED = "vk.message.received"
    }
}
