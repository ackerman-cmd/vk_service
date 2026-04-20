package com.base.vk_service.repository

import com.base.vk_service.domain.VkMessageAttachment
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface VkMessageAttachmentRepository : JpaRepository<VkMessageAttachment, UUID> {
    fun findAllByMessageId(messageId: UUID): List<VkMessageAttachment>
}
