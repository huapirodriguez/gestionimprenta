package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiQuoteSuggestion(
    val materialId: String,
    val materialName: String,
    val widthCm: Double,
    val heightCm: Double,
    val quantity: Int,
    val extraNames: List<String>,
    val suggestedClientName: String?,
    val notes: String,
    val summaryMessage: String
)

class PrintAiRepository {

    private companion object {
        const val TAG = "PrintAiRepo"
        const val PRIMARY_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L

        val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val systemPrompt = content {
        text(
            """
            Sos el Agente Operativo de Inteligencia Artificial de "Taller CMYK", una imprenta digital de gran formato (vinilos, lonas y banderas) en Argentina (moneda: ARS).
            Tus responsabilidades:
            1. Ayudar a calcular presupuestos exactos por metro cuadrado usando EXCLUSIVAMENTE las tarifas por m² y adicionales reales cargados por el usuario en el contexto.
            2. Gestionar y priorizar pedidos del taller (Pendiente -> En Diseño -> En Impresión -> Terminado -> Entregado), recomendando cómo agrupar materiales y anchos de rollo para optimizar tiempo e insumos.
            3. Redactar mensajes claros para clientes y análisis ejecutivos sobre reportes mensuales de ventas.
            Respondé siempre en español rioplatense profesional, directo y práctico, sin inventar precios si un material no figura en el tarifario.
            """.trimIndent()
        )
    }

    private val quoteSchema = Schema.obj(
        properties = mapOf(
            "materialId" to Schema.string(description = "ID exacto del material seleccionado del catálogo"),
            "materialName" to Schema.string(description = "Nombre del material seleccionado"),
            "widthCm" to Schema.double(description = "Ancho en centímetros (convertir metros a cm si el usuario indicó metros)"),
            "heightCm" to Schema.double(description = "Alto en centímetros (convertir metros a cm si el usuario indicó metros)"),
            "quantity" to Schema.integer(description = "Cantidad de piezas o copias (>= 1)"),
            "extraNames" to Schema.array(
                items = Schema.string(),
                description = "Lista de nombres exactos de adicionales del catálogo aplicables"
            ),
            "suggestedClientName" to Schema.string(
                description = "Nombre del cliente mencionado en el pedido si existe",
                nullable = true
            ),
            "notes" to Schema.string(description = "Observaciones técnicas de producción o terminación"),
            "summaryMessage" to Schema.string(description = "Explicación breve en español del presupuesto calculado")
        ),
        optionalProperties = listOf("suggestedClientName")
    )

    private fun buildChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun buildQuoteModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = quoteSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryChatModel by lazy { buildChatModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackChatModel by lazy { buildChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private val primaryQuoteModel by lazy { buildQuoteModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackQuoteModel by lazy { buildQuoteModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun buildShopContextPrompt(
        materials: List<MaterialRate>,
        extras: List<QuoteExtra>,
        orders: List<PrintOrder>,
        clients: List<Client>
    ): String {
        val matText = if (materials.isEmpty()) "Sin materiales cargados." else {
            materials.filter { it.active }.joinToString("\n") {
                "- [${it.id}] ${it.name} (${it.categoryEnum().label}): ${Formatters.formatArs(it.pricePerSqmArs)}/m², mín ${it.minBillableSqm} m², rollo máx ${it.maxRollWidthCm} cm"
            }
        }
        val extText = if (extras.isEmpty()) "Sin adicionales." else {
            extras.filter { it.active }.joinToString("\n") {
                "- ${it.name} (${it.pricingTypeEnum().label}): ${Formatters.formatArs(it.priceArs)}"
            }
        }
        val activeOrders = orders.filter { !it.statusEnum().isTerminal }
        val ordersText = if (activeOrders.isEmpty()) "Sin pedidos activos en cola." else {
            activeOrders.take(15).joinToString("\n") {
                "- ${it.orderNumber} | ${it.clientName} | ${it.statusEnum().label} | ${it.priorityEnum().label} | ${it.itemsSummary} | ${Formatters.formatSqm(it.totalSqm)} | ${Formatters.formatArs(it.totalArs)}"
            }
        }
        return """
[CONTEXTO EN TIEMPO REAL DEL TALLER]
Tarifario activo (ARS por m²):
$matText

Adicionales configurados:
$extText

Cola actual de pedidos (${activeOrders.size} activos de ${orders.size} totales, ${clients.size} clientes registrados):
$ordersText
        """.trimIndent()
    }

    fun streamAssistantChat(
        history: List<Content>,
        userPrompt: String,
        shopContext: String
    ): Flow<String> = flow {
        val fullPrompt = "$shopContext\n\nConsulta del operador:\n$userPrompt"
        val accumulated = StringBuilder()
        runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            accumulated.clear()
            val chat = model.startChat(history = history)
            chat.sendMessageStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
        }
        if (accumulated.isBlank()) {
            throw IllegalStateException("El agente IA devolvió una respuesta vacía.")
        }
    }

    suspend fun generateStructuredQuote(
        naturalLanguageRequest: String,
        materials: List<MaterialRate>,
        extras: List<QuoteExtra>,
        clients: List<Client>
    ): AiQuoteSuggestion {
        val activeMaterials = materials.filter { it.active }
        require(activeMaterials.isNotEmpty()) { "Cargá al menos un material activo antes de cotizar con IA." }

        val matsBlock = activeMaterials.joinToString("\n") {
            "id=${it.id} | nombre=${it.name} | categoria=${it.categoryEnum().label} | precio_m2=${it.pricePerSqmArs} | min_m2=${it.minBillableSqm}"
        }
        val extrasBlock = extras.filter { it.active }.joinToString("\n") {
            "nombre=${it.name} | tipo=${it.pricingTypeEnum().label} | precio=${it.priceArs}"
        }
        val clientsBlock = clients.take(25).joinToString(", ") { it.fullName }

        val prompt = """
Convertí el siguiente pedido en lenguaje natural a una cotización estructurada usando EXACTAMENTE un materialId del catálogo:

Catálogo de materiales:
$matsBlock

Adicionales disponibles:
$extrasBlock

Clientes conocidos: $clientsBlock

Solicitud del cliente / operador:
"$naturalLanguageRequest"
        """.trimIndent()

        val jsonString = runWithFallback(primaryQuoteModel, fallbackQuoteModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("No se pudo generar la cotización estructurada.")
        }

        val obj = JSONObject(jsonString)
        val rawMatId = obj.optString("materialId")
        val matchedMat = activeMaterials.firstOrNull { it.id == rawMatId }
            ?: activeMaterials.firstOrNull { it.name.equals(obj.optString("materialName"), ignoreCase = true) }
            ?: activeMaterials.first()

        val extrasArray = obj.optJSONArray("extraNames")
        val extraNames = buildList {
            if (extrasArray != null) {
                for (i in 0 until extrasArray.length()) {
                    val name = extrasArray.optString(i)
                    if (name.isNotBlank()) add(name)
                }
            }
        }

        val widthCm = obj.optDouble("widthCm", 100.0).coerceIn(5.0, 2000.0)
        val heightCm = obj.optDouble("heightCm", 100.0).coerceIn(5.0, 2000.0)
        val quantity = obj.optInt("quantity", 1).coerceIn(1, 500)

        return AiQuoteSuggestion(
            materialId = matchedMat.id,
            materialName = matchedMat.name,
            widthCm = widthCm,
            heightCm = heightCm,
            quantity = quantity,
            extraNames = extraNames,
            suggestedClientName = obj.optString("suggestedClientName").takeIf { it.isNotBlank() && it != "null" },
            notes = obj.optString("notes", ""),
            summaryMessage = obj.optString("summaryMessage", "Cotización preparada por Taller CMYK IA.")
        )
    }

    fun streamMonthlyReportInsights(summary: MonthlyReportSummary): Flow<String> = flow {
        val breakdownLines = summary.categoryBreakdown.joinToString("\n") {
            "- ${it.category.label}: ${Formatters.formatArs(it.revenueArs)} (${Formatters.formatSqm(it.totalSqm)}, ${it.itemCount} ítems)"
        }
        val topClientsLines = if (summary.topClients.isEmpty()) "Sin datos aún." else {
            summary.topClients.joinToString("\n") { "- ${it.first}: ${Formatters.formatArs(it.second)}" }
        }
        val prompt = """
Generá un informe ejecutivo mensual conciso y accionable para el dueño de la imprenta sobre ${Formatters.formatYearMonthLabel(summary.yearMonth)}:
- Facturación neta: ${Formatters.formatArs(summary.totalRevenueArs)}
- Pedidos válidos: ${summary.activeOrdersCount} (Cancelados: ${summary.cancelledCount})
- Ticket promedio: ${Formatters.formatArs(summary.averageTicketArs)}
- Superficie impresa total: ${Formatters.formatSqm(summary.totalSqmPrinted)}

Desglose por rubro:
$breakdownLines

Principales clientes del mes:
$topClientsLines

Incluí: 1) Diagnóstico general, 2) Rubro líder y oportunidad comercial, 3) 2 recomendaciones concretas para mejorar rentabilidad o rotación el próximo mes.
        """.trimIndent()

        val accumulated = StringBuilder()
        runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            accumulated.clear()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
        }
        if (accumulated.isBlank()) {
            throw IllegalStateException("No se pudo generar el análisis mensual.")
        }
    }
}
