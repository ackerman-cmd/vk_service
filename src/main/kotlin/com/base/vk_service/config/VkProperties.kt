package com.base.vk_service.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "vk")
data class VkProperties(
    val api: ApiProps,
) {
    data class ApiProps(
        val key: String,
        val version: String = "5.199",
        val baseUrl: String = "https://api.vk.com/method",
        val groupId: Long,
    )
}
