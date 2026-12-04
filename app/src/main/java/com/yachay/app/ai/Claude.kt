package com.yachay.app.ai

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.messages.CacheControlEphemeral
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.TextBlockParam
import com.anthropic.models.messages.ThinkingConfigDisabled
import java.time.Duration
import com.anthropic.models.beta.messages.MessageCreateParams as BetaParams

/**
 * Qué modelo hace cada cosa. La regla: el trabajo largo y delicado (apuntes, guía de examen) va al
 * modelo grande; todo lo corto y repetido (tarjetas, cuestionarios, fotos, chat) al chico, que
 * cuesta 40 veces menos y responde en segundos.
 */
object Models {
    /** Apuntes y guías: Claude Opus 5.5 (US$4 / US$20 por millón de tokens de entrada / salida). */
    const val DEEP = "claude-opus-5-5"

    /** Tarjetas, cuestionarios, fotos, chat, pendientes: Claude Haiku 5.5 (US$0.10 / US$0.50). */
    const val FAST = "claude-haiku-5-5"
}

/** Un error para mostrarle al estudiante tal cual, ya en español. */
class AiException(message: String) : Exception(message)

/** El texto que devolvió Claude. [truncated] = se acabó el espacio antes de terminar. */
data class AiText(val text: String, val truncated: Boolean)

/** Lo común a todos los pedidos a Claude: la clave, el cliente, el streaming y los errores. */
class Claude(private val apiKey: () -> String?) {
    fun hasKey(): Boolean = apiKey() != null

    /**
     * Pedido al modelo rápido ([Models.FAST]).
     *
     * [context] va en el system con caché: en un chat se manda igual en cada pregunta, así que desde
     * la segunda se cobra a una décima parte. [think] = false apaga el razonamiento para las
     * extracciones simples (más rápido y barato).
     */
    fun fast(
        system: String,
        content: List<ContentBlockParam>,
        maxTokens: Long = 8_000,
        think: Boolean = false,
        context: String? = null,
        history: List<Pair<String, String>> = emptyList(),
        onText: ((String) -> Unit)? = null,
    ): AiText {
        val key = apiKey() ?: throw AiException(MISSING_KEY)
        val systemBlocks =
            buildList {
                add(TextBlockParam.builder().text(system).build())
                if (context != null) {
                    add(TextBlockParam.builder().text(context).cacheControl(CacheControlEphemeral.builder().build()).build())
                }
            }
        val builder =
            MessageCreateParams.builder()
                .model(Models.FAST)
                .maxTokens(maxTokens)
                .systemOfTextBlockParams(systemBlocks)
        if (!think) builder.thinking(ThinkingConfigDisabled.builder().build())
        history.forEach { (question, answer) ->
            builder.addUserMessage(question)
            builder.addAssistantMessage(answer)
        }
        builder.addUserMessageOfContentBlockParams(content)
        val text = StringBuilder()
        var stop: StopReason? = null
        try {
            withClient(key) { client ->
                client.messages().createStreaming(builder.build()).use { stream ->
                    stream.stream().forEach { event ->
                        event.contentBlockDelta().flatMap { it.delta().text() }.ifPresent {
                            text.append(it.text())
                            onText?.invoke(text.toString())
                        }
                        event.messageDelta().flatMap { it.delta().stopReason() }.ifPresent { stop = it }
                    }
                }
            }
        } catch (e: AiException) {
            throw e
        } catch (e: Exception) {
            throw AiException(describe(e))
        }
        if (stop == StopReason.REFUSAL) throw AiException(REFUSED)
        return AiText(text.toString(), truncated = stop == StopReason.MAX_TOKENS)
    }

    /** Atajo para un pedido de sólo texto al modelo rápido. */
    fun fastText(
        system: String,
        user: String,
        maxTokens: Long = 8_000,
        think: Boolean = false,
        onText: ((String) -> Unit)? = null,
    ): AiText = fast(system, listOf(ContentBlockParam.ofText(user)), maxTokens, think, onText = onText)

    /**
     * Pedido al modelo grande ([Models.DEEP]) con streaming. Si un filtro de seguridad rechaza el
     * pedido, el servidor lo reintenta solo con otro modelo (server-side fallback).
     */
    fun deep(
        system: String,
        content: List<BetaContentBlockParam>,
        maxTokens: Long = 32_000,
        onText: (String) -> Unit,
    ): AiText {
        val key = apiKey() ?: throw AiException(MISSING_KEY)
        val params =
            BetaParams.builder()
                .model(Models.DEEP)
                .maxTokens(maxTokens)
                .system(system)
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.MEDIUM).build())
                .addBeta(FALLBACK_BETA)
                .fallbacksDefault()
                .addUserMessageOfContentBlockParams(content)
                .build()
        val text = StringBuilder()
        var stop: BetaStopReason? = null
        try {
            withClient(key) { client ->
                client.beta().messages().createStreaming(params).use { stream ->
                    stream.stream().forEach { event ->
                        event.contentBlockDelta().flatMap { it.delta().text() }.ifPresent {
                            text.append(it.text())
                            onText(text.toString())
                        }
                        event.messageDelta().flatMap { it.delta().stopReason() }.ifPresent { stop = it }
                    }
                }
            }
        } catch (e: Exception) {
            throw AiException(describe(e))
        }
        if (stop == BetaStopReason.REFUSAL) throw AiException(REFUSED)
        return AiText(text.toString(), truncated = stop == BetaStopReason.MAX_TOKENS)
    }

    companion object {
        const val MISSING_KEY = "Falta tu clave de Claude. Agrégala en Ajustes."
        const val REFUSED = "Claude no pudo responder a este contenido."
        private const val FALLBACK_BETA = "server-side-fallback-2026-07-01"

        inline fun <T> withClient(
            apiKey: String,
            block: (AnthropicClient) -> T,
        ): T {
            val client =
                AnthropicOkHttpClient.builder()
                    .apiKey(apiKey)
                    .timeout(Duration.ofMinutes(20))
                    .maxRetries(3)
                    .build()
            try {
                return block(client)
            } finally {
                client.close()
            }
        }

        fun describe(e: Exception): String =
            when (e) {
                is AiException -> e.message ?: ""
                is UnauthorizedException -> "La clave de Claude no es válida. Revísala en Ajustes."
                is PermissionDeniedException -> "Tu clave no tiene permiso para este modelo."
                is RateLimitException -> "Demasiados pedidos seguidos. Espera un minuto y vuelve a intentar."
                is AnthropicServiceException ->
                    "El servicio respondió con un error (${e.statusCode()}): " +
                        e.apiMessage().orElse("sin detalle") + ". Vuelve a intentar."
                is AnthropicIoException -> "Sin conexión a internet. Vuelve a intentar cuando tengas señal."
                else -> e.message ?: e.javaClass.simpleName
            }
    }
}
