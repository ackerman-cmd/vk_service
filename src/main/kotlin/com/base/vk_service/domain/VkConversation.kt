package com.base.vk_service.domain

import jakarta.persistence.*
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "vk_conversation", schema = "vk_service")
class VkConversation(
    @Id
    val id: UUID = UUID.randomUUID(),

    @Column(name = "peer_id", nullable = false)
    val peerId: Long,

    @Column(name = "status", nullable = false)
    @Enumerated(EnumType.STRING)
    var status: VkConversationStatus = VkConversationStatus.OPEN,

    @Column(name = "case_id")
    var caseId: UUID? = null,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
)

enum class VkConversationStatus { OPEN, CLOSED }
