package com.base.vk_service.service

import com.base.vk_service.domain.OutboxEvent
import com.base.vk_service.domain.OutboxStatus
import com.base.vk_service.repository.OutboxEventRepository
import org.slf4j.LoggerFactory
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Service
class OutboxPublisherService(
    private val outboxEventRepository: OutboxEventRepository,
    private val kafkaTemplate: KafkaTemplate<String, String>,
) {
    private val log = LoggerFactory.getLogger(OutboxPublisherService::class.java)

    @Scheduled(fixedDelay = 5_000)
    @Transactional
    fun publishPendingEvents() {
        val events = outboxEventRepository.findPendingEvents(Instant.now())
        if (events.isEmpty()) return

        for (event in events) {
            try {
                kafkaTemplate.send(event.eventType, event.aggregateId, event.payloadJson).get()
                event.status = OutboxStatus.PUBLISHED
                log.debug("Published outbox event id={} type={}", event.id, event.eventType)
            } catch (ex: Exception) {
                event.retryCount++
                event.nextRetryAt = Instant.now().plusSeconds(30L * event.retryCount)
                if (event.retryCount >= 5) {
                    event.status = OutboxStatus.FAILED
                    log.error("Outbox event permanently failed id={} type={}: {}", event.id, event.eventType, ex.message)
                } else {
                    log.warn("Outbox event retry {}/5 id={} type={}: {}", event.retryCount, event.id, event.eventType, ex.message)
                }
            }
            outboxEventRepository.save(event)
        }
    }
}
