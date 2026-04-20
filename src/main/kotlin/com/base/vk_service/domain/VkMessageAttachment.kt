package com.base.vk_service.domain

import jakarta.persistence.*
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "vk_message_attachment", schema = "vk_service")
class VkMessageAttachment(
    @Id
    val id: UUID = UUID.randomUUID(),

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "message_id", nullable = false)
    val message: VkMessage,

    /** photo, doc, audio_message */
    @Column(name = "attachment_type", nullable = false, length = 50)
    val attachmentType: String,

    /** Original filename or VK title */
    @Column(name = "file_name", nullable = false)
    val fileName: String,

    @Column(name = "mime_type", nullable = false, length = 100)
    val mimeType: String,

    /** S3/MinIO object key */
    @Column(name = "s3_key", nullable = false)
    val s3Key: String,

    /** Full URL accessible from internal network */
    @Column(name = "s3_url", nullable = false)
    val s3Url: String,

    /** Original VK URL (may expire) */
    @Column(name = "original_url")
    val originalUrl: String? = null,

    @Column(name = "file_size")
    val fileSize: Long? = null,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),
)
