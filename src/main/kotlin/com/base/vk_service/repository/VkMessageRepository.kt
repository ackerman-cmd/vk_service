package com.base.vk_service.repository

import com.base.vk_service.domain.VkMessage
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface VkMessageRepository : JpaRepository<VkMessage, UUID>
