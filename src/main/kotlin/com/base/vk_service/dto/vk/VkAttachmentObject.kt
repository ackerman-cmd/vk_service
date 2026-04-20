package com.base.vk_service.dto.vk

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty

@JsonIgnoreProperties(ignoreUnknown = true)
data class VkAttachmentObject(
    @JsonProperty("type") val type: String = "",
    @JsonProperty("photo") val photo: VkPhotoAttachment? = null,
    @JsonProperty("doc") val doc: VkDocAttachment? = null,
    @JsonProperty("audio_message") val audioMessage: VkAudioMessageAttachment? = null,
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class VkPhotoAttachment(
    @JsonProperty("id") val id: Long = 0,
    @JsonProperty("owner_id") val ownerId: Long = 0,
    @JsonProperty("access_key") val accessKey: String? = null,
    @JsonProperty("sizes") val sizes: List<VkPhotoSize> = emptyList(),
) {
    /** Returns URL of the largest available size. */
    fun bestUrl(): String =
        sizes.maxByOrNull { it.width * it.height }?.url ?: ""

    fun attachmentString(): String =
        if (accessKey != null) "photo${ownerId}_${id}_${accessKey}"
        else "photo${ownerId}_${id}"
}

@JsonIgnoreProperties(ignoreUnknown = true)
data class VkPhotoSize(
    @JsonProperty("type") val type: String = "",
    @JsonProperty("url") val url: String = "",
    @JsonProperty("width") val width: Int = 0,
    @JsonProperty("height") val height: Int = 0,
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class VkDocAttachment(
    @JsonProperty("id") val id: Long = 0,
    @JsonProperty("owner_id") val ownerId: Long = 0,
    @JsonProperty("title") val title: String = "",
    @JsonProperty("url") val url: String = "",
    @JsonProperty("ext") val ext: String = "",
    @JsonProperty("size") val size: Long = 0,
    @JsonProperty("access_key") val accessKey: String? = null,
) {
    fun attachmentString(): String =
        if (accessKey != null) "doc${ownerId}_${id}_${accessKey}"
        else "doc${ownerId}_${id}"
}

@JsonIgnoreProperties(ignoreUnknown = true)
data class VkAudioMessageAttachment(
    @JsonProperty("id") val id: Long = 0,
    @JsonProperty("owner_id") val ownerId: Long = 0,
    @JsonProperty("link_mp3") val linkMp3: String = "",
    @JsonProperty("link_ogg") val linkOgg: String = "",
    @JsonProperty("duration") val duration: Int = 0,
)
