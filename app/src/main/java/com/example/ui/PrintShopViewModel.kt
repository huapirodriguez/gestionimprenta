package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiQuoteSuggestion
import com.example.data.CategoryBreakdown
import com.example.data.Client
import com.example.data.EmailDraft
import com.example.data.EmailDraftHelper
import com.example.data.Formatters
import com.example.data.MaterialCategory
import com.example.data.MaterialRate
import com.example.data.MonthlyReportSummary
import com.example.data.OrderPriority
import com.example.data.OrderStatus
import com.example.data.PrintAiRepository
import com.example.data.PrintOrder
import com.example.data.PrintShopRepository
import com.example.data.QuoteDraftLine
import com.example.data.QuoteExtra
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

enum class AppTab(val label: String) {
    ORDERS("Pedidos"),
    QUOTE("Cotizar"),
    AI_AGENT("Agente IA"),
    CLIENTS("Clientes"),
    REPORTS("Reportes")
}

data class QuoteCalculatorState(
    val selectedCategory: MaterialCategory = MaterialCategory.VINILO,
    val selectedMaterialId: String? = null,
    val widthInput: String = "100",
    val heightInput: String = "100",
    val useMetersUnit: Boolean = false,
    val quantityInput: String = "1",
    val selectedExtraIds: Set<String> = emptySet(),
    val extraUnitsInput: String = "1",
    val draftLines: List<QuoteDraftLine> = emptyList(),
    val discountArsInput: String = "0",
    val selectedClientId: String? = null,
    val priority: OrderPriority = OrderPriority.NORMAL,
    val dueDateLabel: String = "",
    val notes: String = ""
)

data class ChatUiMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val quoteSuggestion: AiQuoteSuggestion? = null,
    val isError: Boolean = false
)

sealed interface PrintShopEvent {
    data class ShowMessage(val message: String) : PrintShopEvent
    data class LaunchEmailDraft(val draft: EmailDraft) : PrintShopEvent
    data class NavigateToTab(val tab: AppTab) : PrintShopEvent
}

class PrintShopViewModel(
    private val repository: PrintShopRepository,
    private val aiRepository: PrintAiRepository,
    private val currentUserId: String
) : ViewModel() {

    private companion object {
        const val TAG = "PrintShopVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    private fun <T> FlowWrapper(
        flow: kotlinx.coroutines.flow.Flow<T>,
        fallbackMsg: String
    ): StateFlow<DataUiState<T>> =
        flow.map<T, DataUiState<T>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackMsg, rootError)
                emit(DataUiState.Error(rootError.localizedMessage ?: fallbackMsg))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = DataUiState.Loading
            )

    val materialsState: StateFlow<DataUiState<List<MaterialRate>>> =
        FlowWrapper(repository.observeMaterials(currentUserId), "Error al cargar materiales")

    val extrasState: StateFlow<DataUiState<List<QuoteExtra>>> =
        FlowWrapper(repository.observeExtras(currentUserId), "Error al cargar adicionales")

    val clientsState: StateFlow<DataUiState<List<Client>>> =
        FlowWrapper(repository.observeClients(currentUserId), "Error al cargar clientes")

    val ordersState: StateFlow<DataUiState<List<PrintOrder>>> =
        FlowWrapper(repository.observeOrders(currentUserId), "Error al cargar pedidos")

    private val _calculatorState = MutableStateFlow(QuoteCalculatorState())
    val calculatorState: StateFlow<QuoteCalculatorState> = _calculatorState.asStateFlow()

    private val _selectedYearMonth = MutableStateFlow(Formatters.currentYearMonth())
    val selectedYearMonth: StateFlow<String> = _selectedYearMonth.asStateFlow()

    private val _aiMessages = MutableStateFlow(
        listOf(
            ChatUiMessage(
                isUser = false,
                text = "¡Hola! Soy el Agente IA de Taller CMYK. Puedo cotizar vinilos, lonas y banderas usando tus tarifas reales por m², organizar la cola de impresión del día o analizar las ventas del mes."
            )
        )
    )
    val aiMessages: StateFlow<List<ChatUiMessage>> = _aiMessages.asStateFlow()

    private val _aiStreamingText = MutableStateFlow<String?>(null)
    val aiStreamingText: StateFlow<String?> = _aiStreamingText.asStateFlow()

    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    private val _reportAiInsights = MutableStateFlow<DataUiState<String>?>(null)
    val reportAiInsights: StateFlow<DataUiState<String>?> = _reportAiInsights.asStateFlow()

    private val _isSavingOrder = MutableStateFlow(false)
    val isSavingOrder: StateFlow<Boolean> = _isSavingOrder.asStateFlow()

    private val _events = MutableSharedFlow<PrintShopEvent>()
    val events = _events.asSharedFlow()

    private val aiHistory = mutableListOf<Content>()

    val availableMonths: StateFlow<List<String>> = ordersState
        .map { state ->
            val current = Formatters.currentYearMonth()
            val fromOrders = (state as? DataUiState.Success)?.data
                ?.mapNotNull { it.yearMonth.takeIf { ym -> ym.matches(Regex("^\\d{4}-\\d{2}$")) } }
                ?: emptyList()
            (fromOrders + current).distinct().sortedDescending()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), listOf(Formatters.currentYearMonth()))

    val monthlyReport: StateFlow<MonthlyReportSummary> = combine(ordersState, _selectedYearMonth) { state, ym ->
        val allOrders = (state as? DataUiState.Success)?.data.orEmpty()
        val monthOrders = allOrders.filter { it.yearMonth == ym }
        val validOrders = monthOrders.filter { it.statusEnum() != OrderStatus.CANCELADO }
        val cancelled = monthOrders.count { it.statusEnum() == OrderStatus.CANCELADO }
        val totalRev = validOrders.sumOf { it.totalArs }
        val totalSqm = validOrders.sumOf { it.totalSqm }
        val avgTicket = if (validOrders.isNotEmpty()) totalRev / validOrders.size else 0.0

        val catMap = MaterialCategory.entries.associateWith { Triple(0.0, 0.0, 0) }.toMutableMap()
        validOrders.forEach { order ->
            order.items.forEach { item ->
                val cat = MaterialCategory.fromWire(item.category)
                val prev = catMap[cat] ?: Triple(0.0, 0.0, 0)
                catMap[cat] = Triple(
                    prev.first + item.lineTotalArs,
                    prev.second + item.areaSqm,
                    prev.third + item.quantity.toInt()
                )
            }
        }
        val breakdown = MaterialCategory.entries.map { cat ->
            val triple = catMap[cat] ?: Triple(0.0, 0.0, 0)
            CategoryBreakdown(cat, triple.first, triple.second, triple.third)
        }
        val topClients = validOrders
            .groupBy { it.clientName }
            .mapValues { (_, list) -> list.sumOf { it.totalArs } }
            .entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key to it.value }

        MonthlyReportSummary(
            yearMonth = ym,
            totalRevenueArs = totalRev,
            ordersCount = monthOrders.size,
            activeOrdersCount = validOrders.size,
            cancelledCount = cancelled,
            averageTicketArs = avgTicket,
            totalSqmPrinted = totalSqm,
            categoryBreakdown = breakdown,
            topClients = topClients
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        MonthlyReportSummary(
            yearMonth = Formatters.currentYearMonth(),
            totalRevenueArs = 0.0,
            ordersCount = 0,
            activeOrdersCount = 0,
            cancelledCount = 0,
            averageTicketArs = 0.0,
            totalSqmPrinted = 0.0,
            categoryBreakdown = MaterialCategory.entries.map { CategoryBreakdown(it, 0.0, 0.0, 0) },
            topClients = emptyList()
        )
    )

    init {
        viewModelScope.launch {
            val res = repository.seedDefaultCatalogIfEmpty(currentUserId)
            res.onFailure { err ->
                Log.w(TAG, "No se pudo inicializar catálogo base: ${err.message}")
            }
        }
    }

    // --- CALCULATOR ACTIONS ---
    fun selectCategory(category: MaterialCategory) {
        val mats = (materialsState.value as? DataUiState.Success)?.data.orEmpty()
        val firstMatch = mats.firstOrNull { it.active && it.categoryEnum() == category }
        _calculatorState.update {
            it.copy(
                selectedCategory = category,
                selectedMaterialId = firstMatch?.id
            )
        }
    }

    fun selectMaterial(material: MaterialRate) {
        _calculatorState.update {
            it.copy(
                selectedCategory = material.categoryEnum(),
                selectedMaterialId = material.id
            )
        }
    }

    fun updateWidthInput(value: String) = _calculatorState.update { it.copy(widthInput = value) }
    fun updateHeightInput(value: String) = _calculatorState.update { it.copy(heightInput = value) }
    fun toggleUnitMode(useMeters: Boolean) {
        _calculatorState.update { state ->
            if (state.useMetersUnit == useMeters) return@update state
            val w = state.widthInput.replace(',', '.').toDoubleOrNull()
            val h = state.heightInput.replace(',', '.').toDoubleOrNull()
            val newW = w?.let { if (useMeters) String.format("%.2f", it / 100.0) else (it * 100.0).toInt().toString() } ?: state.widthInput
            val newH = h?.let { if (useMeters) String.format("%.2f", it / 100.0) else (it * 100.0).toInt().toString() } ?: state.heightInput
            state.copy(useMetersUnit = useMeters, widthInput = newW, heightInput = newH)
        }
    }

    fun updateQuantityInput(value: String) = _calculatorState.update { it.copy(quantityInput = value) }
    fun updateExtraUnitsInput(value: String) = _calculatorState.update { it.copy(extraUnitsInput = value) }
    fun updateDiscountInput(value: String) = _calculatorState.update { it.copy(discountArsInput = value) }
    fun updateDueDateLabel(value: String) = _calculatorState.update { it.copy(dueDateLabel = value) }
    fun updateOrderNotes(value: String) = _calculatorState.update { it.copy(notes = value) }
    fun updatePriority(priority: OrderPriority) = _calculatorState.update { it.copy(priority = priority) }
    fun selectClientForQuote(clientId: String?) = _calculatorState.update { it.copy(selectedClientId = clientId) }

    fun toggleExtraSelection(extraId: String) {
        _calculatorState.update { state ->
            val updated = if (extraId in state.selectedExtraIds) {
                state.selectedExtraIds - extraId
            } else {
                state.selectedExtraIds + extraId
            }
            state.copy(selectedExtraIds = updated)
        }
    }

    fun currentPreviewLine(materials: List<MaterialRate>, extras: List<QuoteExtra>): QuoteDraftLine? {
        val st = _calculatorState.value
        val activeMats = materials.filter { it.active }
        val mat = activeMats.firstOrNull { it.id == st.selectedMaterialId }
            ?: activeMats.firstOrNull { it.categoryEnum() == st.selectedCategory }
            ?: activeMats.firstOrNull()
            ?: return null

        val rawW = st.widthInput.replace(',', '.').toDoubleOrNull() ?: return null
        val rawH = st.heightInput.replace(',', '.').toDoubleOrNull() ?: return null
        val wCm = if (st.useMetersUnit) rawW * 100.0 else rawW
        val hCm = if (st.useMetersUnit) rawH * 100.0 else rawH
        val qty = st.quantityInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
        if (wCm <= 0.0 || hCm <= 0.0) return null

        val chosenExtras = extras.filter { it.active && it.id in st.selectedExtraIds }
        val extraUnits = st.extraUnitsInput.toIntOrNull()?.coerceAtLeast(1) ?: qty

        return QuoteDraftLine(
            localId = "preview",
            material = mat,
            widthCm = wCm,
            heightCm = hCm,
            quantity = qty,
            selectedExtras = chosenExtras,
            extraUnitsOverride = extraUnits
        )
    }

    fun addCurrentLineToQuote() {
        val mats = (materialsState.value as? DataUiState.Success)?.data.orEmpty()
        val exts = (extrasState.value as? DataUiState.Success)?.data.orEmpty()
        val preview = currentPreviewLine(mats, exts)
        if (preview == null) {
            emitMessage("Ingresá medidas válidas mayores a 0 y seleccioná un material.")
            return
        }
        _calculatorState.update {
            it.copy(
                draftLines = it.draftLines + preview.copy(localId = UUID.randomUUID().toString())
            )
        }
        emitMessage("Ítem agregado al presupuesto.")
    }

    fun removeDraftLine(localId: String) {
        _calculatorState.update { it.copy(draftLines = it.draftLines.filterNot { line -> line.localId == localId }) }
    }

    fun clearQuoteDraft() {
        _calculatorState.update {
            QuoteCalculatorState(
                selectedCategory = it.selectedCategory,
                selectedMaterialId = it.selectedMaterialId
            )
        }
    }

    fun confirmQuoteAsOrder(alsoSendEmailConfirmation: Boolean = false) {
        val mats = (materialsState.value as? DataUiState.Success)?.data.orEmpty()
        val exts = (extrasState.value as? DataUiState.Success)?.data.orEmpty()
        val clients = (clientsState.value as? DataUiState.Success)?.data.orEmpty()
        val existingOrders = (ordersState.value as? DataUiState.Success)?.data.orEmpty()
        val st = _calculatorState.value

        val lines = st.draftLines.ifEmpty {
            listOfNotNull(currentPreviewLine(mats, exts))
        }
        if (lines.isEmpty()) {
            emitMessage("Completá al menos un ítem válido para generar el pedido.")
            return
        }

        val client = clients.firstOrNull { it.id == st.selectedClientId }
        if (client == null) {
            emitMessage("Seleccioná o creá un cliente para asociar el pedido.")
            return
        }

        val discount = st.discountArsInput.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val nextNum = "PED-${Formatters.currentYearMonth().take(4)}-${(existingOrders.size + 1).toString().padStart(4, '0')}"

        viewModelScope.launch {
            _isSavingOrder.value = true
            val res = repository.createOrderFromQuote(
                userId = currentUserId,
                client = client,
                lines = lines,
                discountArs = discount,
                priority = st.priority,
                dueDateLabel = st.dueDateLabel,
                notes = st.notes,
                orderNumberHint = nextNum
            )
            _isSavingOrder.value = false
            res.onSuccess { createdOrder ->
                clearQuoteDraft()
                emitMessage("Pedido ${createdOrder.orderNumber} creado (${Formatters.formatArs(createdOrder.totalArs)}).")
                if (alsoSendEmailConfirmation) {
                    _events.emit(PrintShopEvent.LaunchEmailDraft(EmailDraftHelper.buildStatusChangeDraft(createdOrder, OrderStatus.PENDIENTE)))
                }
                _events.emit(PrintShopEvent.NavigateToTab(AppTab.ORDERS))
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "No se pudo guardar el pedido.")
            }
        }
    }

    // --- ORDERS ACTIONS ---
    fun changeOrderStatus(order: PrintOrder, newStatus: OrderStatus, autoOpenEmailDraft: Boolean = true) {
        if (order.statusEnum() == newStatus) return
        viewModelScope.launch {
            val res = repository.updateOrderStatus(
                userId = currentUserId,
                order = order,
                newStatus = newStatus,
                recordEmailDraft = autoOpenEmailDraft
            )
            res.onSuccess {
                emitMessage("Pedido ${order.orderNumber} actualizado a ${newStatus.label}.")
                if (autoOpenEmailDraft && order.clientEmail.isNotBlank()) {
                    val draft = EmailDraftHelper.buildStatusChangeDraft(order, newStatus)
                    _events.emit(PrintShopEvent.LaunchEmailDraft(draft))
                }
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Error al actualizar estado.")
            }
        }
    }

    fun resendOrderEmailDraft(order: PrintOrder) {
        viewModelScope.launch {
            repository.logEmailDraftResent(currentUserId, order)
            val draft = EmailDraftHelper.buildStatusChangeDraft(order, order.statusEnum())
            _events.emit(PrintShopEvent.LaunchEmailDraft(draft))
        }
    }

    fun updateOrderMetadata(orderId: String, priority: OrderPriority, dueDateLabel: String, notes: String) {
        viewModelScope.launch {
            val res = repository.updateOrderMetadata(currentUserId, orderId, priority, dueDateLabel, notes)
            res.onSuccess { emitMessage("Detalles del pedido actualizados.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Error al guardar cambios.") }
        }
    }

    fun deleteOrder(orderId: String) {
        viewModelScope.launch {
            repository.deleteOrder(currentUserId, orderId)
                .onSuccess { emitMessage("Pedido eliminado.") }
                .onFailure { emitMessage(it.localizedMessage ?: "No se pudo eliminar el pedido.") }
        }
    }

    // --- CLIENTS ACTIONS ---
    fun saveClient(client: Client, autoSelectInQuote: Boolean = false) {
        viewModelScope.launch {
            val res = repository.saveClient(currentUserId, client)
            res.onSuccess { savedId ->
                if (autoSelectInQuote) {
                    _calculatorState.update { it.copy(selectedClientId = savedId) }
                }
                emitMessage("Cliente ${client.firstName} ${client.lastName} guardado.")
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "No se pudo guardar el cliente.")
            }
        }
    }

    fun startQuoteForClient(client: Client) {
        _calculatorState.update { it.copy(selectedClientId = client.id) }
        viewModelScope.launch {
            _events.emit(PrintShopEvent.NavigateToTab(AppTab.QUOTE))
        }
    }

    // --- TARIFFS & EXTRAS ACTIONS ---
    fun saveMaterial(material: MaterialRate) {
        viewModelScope.launch {
            repository.saveMaterial(currentUserId, material)
                .onSuccess { emitMessage("Tarifa '${material.name}' guardada.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Error al guardar material.") }
        }
    }

    fun deleteMaterial(materialId: String) {
        viewModelScope.launch {
            repository.deleteMaterial(currentUserId, materialId)
                .onSuccess { emitMessage("Material eliminado.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Error al eliminar material.") }
        }
    }

    fun saveExtra(extra: QuoteExtra) {
        viewModelScope.launch {
            repository.saveExtra(currentUserId, extra)
                .onSuccess { emitMessage("Adicional '${extra.name}' guardado.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Error al guardar adicional.") }
        }
    }

    fun deleteExtra(extraId: String) {
        viewModelScope.launch {
            repository.deleteExtra(currentUserId, extraId)
                .onSuccess { emitMessage("Adicional eliminado.") }
                .onFailure { emitMessage(it.localizedMessage ?: "Error al eliminar adicional.") }
        }
    }

    // --- REPORTS ACTIONS ---
    fun selectReportMonth(yearMonth: String) {
        _selectedYearMonth.value = yearMonth
        _reportAiInsights.value = null
    }

    fun generateMonthlyAiInsights() {
        val summary = monthlyReport.value
        viewModelScope.launch {
            _reportAiInsights.value = DataUiState.Loading
            try {
                var latest = ""
                aiRepository.streamMonthlyReportInsights(summary).collect { text ->
                    latest = text
                    _reportAiInsights.value = DataUiState.Success(text)
                }
                if (latest.isBlank()) {
                    _reportAiInsights.value = DataUiState.Error("No se recibió respuesta del agente.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Monthly AI insights timed out", e)
                _reportAiInsights.value = DataUiState.Error("Tiempo de espera agotado al analizar el mes. Intentá de nuevo.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Monthly AI insights failed", e)
                _reportAiInsights.value = DataUiState.Error(e.localizedMessage ?: "Error al generar análisis mensual.")
            }
        }
    }

    // --- AI AGENT ACTIONS ---
    fun sendAiChatMessage(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty() || _isAiBusy.value) return

        val materials = (materialsState.value as? DataUiState.Success)?.data.orEmpty()
        val extras = (extrasState.value as? DataUiState.Success)?.data.orEmpty()
        val orders = (ordersState.value as? DataUiState.Success)?.data.orEmpty()
        val clients = (clientsState.value as? DataUiState.Success)?.data.orEmpty()
        val contextBlock = aiRepository.buildShopContextPrompt(materials, extras, orders, clients)

        _aiMessages.update { it + ChatUiMessage(isUser = true, text = clean) }

        viewModelScope.launch {
            _isAiBusy.value = true
            _aiStreamingText.value = ""
            try {
                var finalText = ""
                aiRepository.streamAssistantChat(aiHistory.toList(), clean, contextBlock).collect { partial ->
                    finalText = partial
                    _aiStreamingText.value = partial
                }
                _aiStreamingText.value = null
                aiHistory.add(content("user") { text(clean) })
                aiHistory.add(content("model") { text(finalText) })
                _aiMessages.update { it + ChatUiMessage(isUser = false, text = finalText) }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out", e)
                _aiStreamingText.value = null
                _aiMessages.update {
                    it + ChatUiMessage(
                        isUser = false,
                        text = "La solicitud excedió el tiempo de espera. Probá nuevamente.",
                        isError = true
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                _aiStreamingText.value = null
                _aiMessages.update {
                    it + ChatUiMessage(
                        isUser = false,
                        text = e.localizedMessage ?: "No se pudo consultar al Agente IA.",
                        isError = true
                    )
                }
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun generateAiQuoteFromPrompt(naturalRequest: String) {
        val clean = naturalRequest.trim()
        if (clean.isEmpty() || _isAiBusy.value) return

        val materials = (materialsState.value as? DataUiState.Success)?.data.orEmpty()
        val extras = (extrasState.value as? DataUiState.Success)?.data.orEmpty()
        val clients = (clientsState.value as? DataUiState.Success)?.data.orEmpty()

        _aiMessages.update { it + ChatUiMessage(isUser = true, text = "Cotizar: $clean") }

        viewModelScope.launch {
            _isAiBusy.value = true
            try {
                val suggestion = aiRepository.generateStructuredQuote(clean, materials, extras, clients)
                _aiMessages.update {
                    it + ChatUiMessage(
                        isUser = false,
                        text = suggestion.summaryMessage,
                        quoteSuggestion = suggestion
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Structured quote timed out", e)
                _aiMessages.update {
                    it + ChatUiMessage(
                        isUser = false,
                        text = "Tiempo de espera agotado al calcular el presupuesto con IA.",
                        isError = true
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Structured quote failed", e)
                _aiMessages.update {
                    it + ChatUiMessage(
                        isUser = false,
                        text = e.localizedMessage ?: "Error al interpretar el presupuesto.",
                        isError = true
                    )
                }
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun applyAiQuoteSuggestionToCalculator(suggestion: AiQuoteSuggestion) {
        val materials = (materialsState.value as? DataUiState.Success)?.data.orEmpty()
        val extras = (extrasState.value as? DataUiState.Success)?.data.orEmpty()
        val clients = (clientsState.value as? DataUiState.Success)?.data.orEmpty()

        val mat = materials.firstOrNull { it.id == suggestion.materialId }
            ?: materials.firstOrNull { it.active }
        if (mat == null) {
            emitMessage("No hay materiales activos en el tarifario.")
            return
        }

        val matchedExtraIds = extras
            .filter { ext ->
                ext.active && suggestion.extraNames.any { req ->
                    ext.name.contains(req, ignoreCase = true) || req.contains(ext.name, ignoreCase = true)
                }
            }
            .map { it.id }
            .toSet()

        val matchedClientId = suggestion.suggestedClientName?.let { name ->
            clients.firstOrNull { it.fullName.contains(name, ignoreCase = true) }?.id
        }

        val line = QuoteDraftLine(
            localId = UUID.randomUUID().toString(),
            material = mat,
            widthCm = suggestion.widthCm,
            heightCm = suggestion.heightCm,
            quantity = suggestion.quantity,
            selectedExtras = extras.filter { it.id in matchedExtraIds },
            extraUnitsOverride = suggestion.quantity
        )

        _calculatorState.update { state ->
            state.copy(
                selectedCategory = mat.categoryEnum(),
                selectedMaterialId = mat.id,
                useMetersUnit = false,
                widthInput = suggestion.widthCm.toInt().toString(),
                heightInput = suggestion.heightCm.toInt().toString(),
                quantityInput = suggestion.quantity.toString(),
                selectedExtraIds = matchedExtraIds,
                draftLines = state.draftLines + line,
                selectedClientId = matchedClientId ?: state.selectedClientId,
                notes = suggestion.notes.ifBlank { state.notes }
            )
        }

        viewModelScope.launch {
            emitMessage("Presupuesto IA cargado en el Cotizador.")
            _events.emit(PrintShopEvent.NavigateToTab(AppTab.QUOTE))
        }
    }

    private fun emitMessage(message: String) {
        viewModelScope.launch {
            _events.emit(PrintShopEvent.ShowMessage(message))
        }
    }
}
