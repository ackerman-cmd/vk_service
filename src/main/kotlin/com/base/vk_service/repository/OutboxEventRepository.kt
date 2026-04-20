package com.base.vk_service.repository

import com.base.vk_service.domain.OutboxEvent
import com.base.vk_service.domain.OutboxStatus
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

interface OutboxEventRepository : JpaRepository<OutboxEvent, UUID> {

    @Query("""
        SELECT e FROM OutboxEvent e
        WHERE e.status = 'PENDING'
          AND (e.nextRetryAt IS NULL OR e.nextRetryAt <= :now)
        ORDER BY e.createdAt ASC
        LIMIT 50
    """)
    fun findPendingEvents(now: Instant): List<OutboxEvent>
}
