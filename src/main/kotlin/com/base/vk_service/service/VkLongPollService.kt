package com.base.vk_service.service

import com.base.vk_service.config.VkProperties
import com.base.vk_service.dto.vk.VkMessageObject
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import java.time.Duration

/**
 * Подключается к VK Long Poll Server и непрерывно получает события сообщества.
 * Используется вместо Callback API — не требует публичного URL.
 *
 * Протокол:
 * 1. groups.getLongPollServer → key, server, ts
 * 2. GET {server}?act=a_check&key={key}&ts={ts}&wait=25 — держит соединение до 25 с
 * 3. При получении updates — обрабатываем; при failed=1 — обновляем ts; при failed=2,3 — перезапрашиваем сервер
 */
@Service
class VkLongPollService(
    private val vkProperties: VkProperties,
    private val vkWebhookService: VkWebhookService,
    private val objectMapper: ObjectMapper,
) : ApplicationRunner {

    private val log = LoggerFactory.getLogger(VkLongPollService::class.java)

    // RestClient для вызовов VK API (groups.getLongPollServer)
    private val apiClient = RestClient.builder()
        .baseUrl(vkProperties.api.baseUrl)
        .build()

    // RestClient для long poll запросов с увеличенным таймаутом (wait=25 + буфер)
    private val pollClient: RestClient = run {
        val factory = SimpleClientHttpRequestFactory().apply {
            setConnectTimeout(Duration.ofSeconds(10))
            setReadTimeout(Duration.ofSeconds(35))
        }
        RestClient.builder().requestFactory(factory).build()
    }

    override fun run(args: ApplicationArguments) {
        ensureLongPollEnabled()
        Thread(::pollLoop, "vk-longpoll").also { it.isDaemon = true }.start()
        log.info("VK Long Poll thread started for groupId={}", vkProperties.api.groupId)
    }

    /**
     * Включает Long Poll API для группы и подписывается на события message_new.
     * Без этого вызова события сообщений могут не приходить, если не настроены вручную.
     */
    private fun ensureLongPollEnabled() {
        val body = apiClient.get()
            .uri(
                "/groups.setLongPollSettings?group_id={groupId}&access_token={token}&v={v}&enabled=1&message_new=1",
                vkProperties.api.groupId,
                vkProperties.api.key,
                vkProperties.api.version,
            )
            .retrieve()
            .body(String::class.java)
            ?: error("Empty response from groups.setLongPollSettings")

        val root = objectMapper.readTree(body)
        checkVkError(root)
        log.info("VK Long Poll settings configured: message_new enabled for groupId={}", vkProperties.api.groupId)
    }

    private fun pollLoop() {
        while (!Thread.currentThread().isInterrupted) {
            try {
                var server = fetchLongPollServer()
                log.info("Got VK Long Poll server: {}", server.serverUrl)

                while (!Thread.currentThread().isInterrupted) {
                    val result = doPoll(server)

                    when (result.failed) {
                        1 -> {
                            // ts устарел — VK возвращает новый ts в ответе, ключ и сервер менять не нужно
                            log.warn("VK Long Poll ts outdated (failed=1), updating ts")
                            server = server.copy(ts = result.ts ?: server.ts)
                        }
                        2 -> {
                            // key истёк — нужно получить новый сервер (новый key + ts)
                            log.warn("VK Long Poll key expired (failed=2), refreshing server")
                            server = fetchLongPollServer()
                        }
                        3 -> {
                            // данные полностью потеряны — нужно получить новый сервер
                            log.warn("VK Long Poll data lost (failed=3), refreshing server")
                            server = fetchLongPollServer()
                        }
                        else -> {
                            server = server.copy(ts = result.ts ?: server.ts)
                            result.updates.forEach { processUpdate(it) }
                        }
                    }
                }
            } catch (ex: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            } catch (ex: Exception) {
                log.error("VK Long Poll error, retry in 5s: {}", ex.message)
                Thread.sleep(5_000)
            }
        }
    }

    private fun fetchLongPollServer(): LongPollServer {
        val body = apiClient.get()
            .uri(
                "/groups.getLongPollServer?group_id={groupId}&access_token={token}&v={v}",
                vkProperties.api.groupId,
                vkProperties.api.key,
                vkProperties.api.version,
            )
            .retrieve()
            .body(String::class.java)
            ?: error("Empty response from groups.getLongPollServer")

        val root = objectMapper.readTree(body)
        checkVkError(root)
        val r = root.path("response")
        return LongPollServer(
            key = r.path("key").asText(),
            serverUrl = r.path("server").asText(),
            ts = r.path("ts").asText(),
        )
    }

    private fun doPoll(server: LongPollServer): PollResult {
        val body = pollClient.get()
            .uri("${server.serverUrl}?act=a_check&key=${server.key}&ts=${server.ts}&wait=25")
            .retrieve()
            .body(String::class.java)
            ?: return PollResult(ts = server.ts, updates = emptyList(), failed = null)

        val root = objectMapper.readTree(body)
        val failed = if (root.has("failed")) root.path("failed").asInt() else null
        val ts = root.path("ts").asText().takeIf { it.isNotBlank() }
        val updates = if (root.has("updates") && root.path("updates").isArray) {
            root.path("updates").toList()
        } else {
            emptyList()
        }
        return PollResult(ts = ts, updates = updates, failed = failed)
    }

    private fun processUpdate(node: JsonNode) {
        val type = node.path("type").asText()
        if (type != "message_new") {
            log.debug("Ignoring VK event type={}", type)
            return
        }

        val msgNode = node.path("object").path("message")
        if (msgNode.isMissingNode) {
            log.warn("message_new update has no message object")
            return
        }
        try {
            val msg = objectMapper.treeToValue(msgNode, VkMessageObject::class.java)
            vkWebhookService.handleMessageNew(msg)
        } catch (ex: Exception) {
            log.error("Failed to process message_new update: {}", ex.message)
        }
    }

    private fun checkVkError(root: JsonNode) {
        if (root.has("error")) {
            val err = root.path("error")
            error("VK API error ${err.path("error_code").asInt()}: ${err.path("error_msg").asText()}")
        }
    }

    private data class LongPollServer(val key: String, val serverUrl: String, val ts: String)
    private data class PollResult(val ts: String?, val updates: List<JsonNode>, val failed: Int?)
}
