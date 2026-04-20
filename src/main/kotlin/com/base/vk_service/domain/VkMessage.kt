package com.base.vk_service.domain

import jakarta.persistence.*
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "vk_message", schema = "vk_service")
class VkMessage(
    @Id
    val id: UUID = UUID.randomUUID(),

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id", nullable = false)
    val conversation: VkConversation,

    @Column(name = "direction", nullable = false)
    @Enumerated(EnumType.STRING)
    val direction: VkMessageDirection,

    @Column(name = "vk_message_id")
    val vkMessageId: Long? = null,

    @Column(name = "from_id", nullable = false)
    val fromId: Long,

    @Column(name = "text", nullable = false)
    val text: String = "",

    @Column(name = "status", nullable = false)
    @Enumerated(EnumType.STRING)
    var status: VkMessageStatus = VkMessageStatus.RECEIVED,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),
)

enum class VkMessageDirection { INBOUND, OUTBOUND }
enum class VkMessageStatus { RECEIVED, SENT, FAILED }
