package com.base.vk_service.dto.vk

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty

@JsonIgnoreProperties(ignoreUnknown = true)
data class VkMessageObject(
    @JsonProperty("id") val id: Long,
    @JsonProperty("from_id") val fromId: Long,
    @JsonProperty("peer_id") val peerId: Long,
    @JsonProperty("text") val text: String = "",
    @JsonProperty("date") val date: Long = 0,
    @JsonProperty("attachments") val attachments: List<VkAttachmentObject> = emptyList(),
)
