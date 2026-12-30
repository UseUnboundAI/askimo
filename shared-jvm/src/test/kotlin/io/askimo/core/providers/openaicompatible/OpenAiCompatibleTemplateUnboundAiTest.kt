/* SPDX-License-Identifier: AGPLv3
 *
 * Copyright (c) 2026 Askimo
 */
package io.askimo.core.providers.openaicompatible

import com.sun.net.httpserver.HttpServer
import io.askimo.core.context.AppContext
import io.askimo.core.context.ExecutionMode
import io.askimo.test.extensions.AskimoTestHome
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@AskimoTestHome
class OpenAiCompatibleTemplateUnboundAiTest {

    private val template = OpenAiCompatibleTemplate.UNBOUND_AI

    @Test
    fun `Unbound AI uses the public chat endpoint and requires an API key`() {
        assertEquals("Unbound AI", template.displayName)
        assertEquals("UA", template.initials)
        assertEquals("https://api.useunbound.ai/v1", template.baseUrl)
        assertEquals("https://useunbound.ai/settings/api/keys", template.apiKeyUrl)
        assertTrue(template.isApiKeyRequired)
        assertEquals(OpenAiApiMode.CHAT_COMPLETIONS, template.apiMode)
    }

    @Test
    fun `the picker loads only streaming text chat models from the authenticated catalog`() {
        AppContext.reset()
        AppContext.initialize(mode = ExecutionMode.STATELESS_MODE)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            val chat = """"operations":["chat"],"output_modalities":["text"],"capabilities":{"streaming":true}"""
            val catalog = """
                {"data":[
                    {"id":"new-z",$chat,"input_modalities":["text","image"]},
                    {"id":"new-a",$chat},
                    {"id":"new-a",$chat},
                    {"id":"adult",$chat,"adult":true},
                    {"id":"studio",$chat,"studio_endpoint":"/v1/studio"},
                    {"id":"other",$chat,"name":"Spicy Chat"},
                    {"id":"spicy-chat",$chat},
                    {"id":"batch","operations":["chat"],"output_modalities":["text"],"capabilities":{"streaming":false}},
                    {"id":"media","operations":["chat"],"output_modalities":["image"],"capabilities":{"streaming":true}},
                    {"id":"transcript","operations":["transcription"],"output_modalities":["text"],"capabilities":{"streaming":true}},
                    {"id":"unknown"},
                    {$chat}
                ]}
            """.trimIndent().toByteArray()
            server.createContext("/v1/models") { exchange ->
                if (exchange.requestMethod == "GET" && exchange.requestHeaders.getFirst("Authorization") == "Bearer test-key") {
                    exchange.sendResponseHeaders(200, catalog.size.toLong())
                    exchange.responseBody.use { it.write(catalog) }
                } else {
                    exchange.sendResponseHeaders(401, -1)
                    exchange.close()
                }
            }
            server.start()
            val settings = OpenAiCompatibleSettings(
                baseUrl = "http://127.0.0.1:${server.address.port}/v1/",
                isTemplate = true,
                templateName = template.name,
            )
            val factory = OpenAiCompatibleModelFactory()
            assertTrue(factory.availableModels(settings).isEmpty())
            val models = factory.availableModels(settings.copy(apiKey = "test-key"))
            assertEquals(listOf("new-a", "new-z"), models.map { it.modelId })
        } finally {
            server.stop(0)
            AppContext.reset()
        }
    }
}
