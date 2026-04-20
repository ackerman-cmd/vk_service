package com.base.vk_service.repository

import com.base.vk_service.domain.VkConversation
import com.base.vk_service.domain.VkConversationStatus
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface VkConversationRepository : JpaRepository<VkConversation, UUID> {
    fun findByPeerIdAndStatus(peerId: Long, status: VkConversationStatus): VkConversation?
}
