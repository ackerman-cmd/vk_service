package com.base.vk_service.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.s3")
data class S3Properties(
    val endpoint: String,
    val accessKey: String,
    val secretKey: String,
    val bucket: String = "vk-attachments",
    val region: String = "us-east-1",
    val publicUrl: String = "",
)
