package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Formatters
import com.example.data.OrderPriority
import com.example.data.OrderStatus
import com.example.data.PrintOrder
import com.example.ui.DataUiState
import com.example.ui.theme.CmykCyan
import com.example.ui.theme.CmykEmerald
import com.example.ui.theme.CmykMagenta
import com.example.ui.theme.CmykYellow
import com.example.ui.theme.MonoMetricMedium

@Composable
fun OrdersScreen(
    ordersState: DataUiState<List<PrintOrder>>,
    onAdvanceStatus: (PrintOrder, OrderStatus, Boolean) -> Unit,
    onResendEmail: (PrintOrder) -> Unit,
    onUpdateMetadata: (String, OrderPriority, String, String) -> Unit,
    onDeleteOrder: (String) -> Unit,
    onNavigateToQuote: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf<OrderStatus?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var autoSendEmailOnChange by remember { mutableStateOf(true) }
    var selectedOrderId by remember { mutableStateOf<String?>(null) }

    val allOrders = (ordersState as? DataUiState.Success)?.data.orEmpty()
    val activeDetailOrder = selectedOrderId?.let { id -> allOrders.firstOrNull { it.id == id } }

    if (activeDetailOrder != null) {
        BackHandler { selectedOrderId = null }
        OrderDetailView(
            order = activeDetailOrder,
            autoEmailEnabled = autoSendEmailOnChange,
            onBack = { selectedOrderId = null },
            onStatusSelected = { newStatus ->
                onAdvanceStatus(activeDetailOrder, newStatus, autoSendEmailOnChange)
            },
            onResendEmail = { onResendEmail(activeDetailOrder) },
            onSaveMetadata = { priority, due, notes ->
                onUpdateMetadata(activeDetailOrder.id, priority, due, notes)
            },
            onDelete = {
                onDeleteOrder(activeDetailOrder.id)
                selectedOrderId = null
            }
        )
        return
    }

    val filteredOrders = remember(allOrders, selectedFilter, searchQuery) {
        allOrders.filter { order ->
            val matchesFilter = selectedFilter == null || order.statusEnum() == selectedFilter
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                order.orderNumber.contains(q, ignoreCase = true) ||
                order.clientName.contains(q, ignoreCase = true) ||
                order.itemsSummary.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateToQuote,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("orders_new_quote_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Nuevo presupuesto")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Tablero de Pedidos",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Sincronización en tiempo real · Taller CMYK",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Email,
                                    contentDescription = null,
                                    tint = CmykCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text("Auto-Email", style = MaterialTheme.typography.labelSmall)
                                Switch(
                                    checked = autoSendEmailOnChange,
                                    onCheckedChange = { autoSendEmailOnChange = it }
                                )
                            }
                        }
                    }

                    // Live KPI Strip
                    val pendingCount = allOrders.count { it.statusEnum() == OrderStatus.PENDIENTE || it.statusEnum() == OrderStatus.DISENO }
                    val printingCount = allOrders.count { it.statusEnum() == OrderStatus.IMPRESION }
                    val readyCount = allOrders.count { it.statusEnum() == OrderStatus.TERMINADO }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KpiTile(
                            title = "Por producir",
                            value = pendingCount.toString(),
                            accent = CmykYellow,
                            modifier = Modifier.weight(1f)
                        )
                        KpiTile(
                            title = "En plotter",
                            value = printingCount.toString(),
                            accent = CmykCyan,
                            modifier = Modifier.weight(1f)
                        )
                        KpiTile(
                            title = "Listos",
                            value = readyCount.toString(),
                            accent = CmykEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Buscar por cliente, N° de orden o material...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("orders_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedFilter == null,
                            onClick = { selectedFilter = null },
                            label = { Text("Todos (${allOrders.size})") }
                        )
                        OrderStatus.entries.forEach { st ->
                            val count = allOrders.count { it.statusEnum() == st }
                            FilterChip(
                                selected = selectedFilter == st,
                                onClick = { selectedFilter = if (selectedFilter == st) null else st },
                                label = { Text("${st.label} ($count)") }
                            )
                        }
                    }
                }
            }

            when (ordersState) {
                is DataUiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is DataUiState.Error -> {
                    item { ErrorBanner(ordersState.message) }
                }
                is DataUiState.Success -> {
                    if (filteredOrders.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Print,
                                title = if (allOrders.isEmpty()) "Todavía no hay pedidos" else "Sin coincidencias",
                                description = if (allOrders.isEmpty()) {
                                    "Creá tu primer presupuesto por m² de vinilos, lonas o banderas y convertilo en pedido con un toque."
                                } else {
                                    "Probá quitando filtros o buscando otro cliente."
                                },
                                actionLabel = if (allOrders.isEmpty()) "Ir al Cotizador" else null,
                                onAction = if (allOrders.isEmpty()) onNavigateToQuote else null
                            )
                        }
                    } else {
                        items(filteredOrders, key = { it.id }) { order ->
                            OrderCard(
                                order = order,
                                onClick = { selectedOrderId = order.id },
                                onAdvanceNext = { nextStatus ->
                                    onAdvanceStatus(order, nextStatus, autoSendEmailOnChange)
                                }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun OrderCard(
    order: PrintOrder,
    onClick: () -> Unit,
    onAdvanceNext: (OrderStatus) -> Unit
) {
    val status = order.statusEnum()
    val nextStatus = status.nextRecommended()
    val isUrgent = order.priorityEnum() == OrderPriority.URGENTE

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("order_card_${order.orderNumber}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isUrgent && !status.isTerminal) CmykMagenta.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = order.orderNumber,
                        style = MaterialTheme.typography.labelMedium,
                        color = CmykCyan,
                        fontWeight = FontWeight.Bold
                    )
                    if (isUrgent && !status.isTerminal) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CmykMagenta.copy(alpha = 0.18f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.PriorityHigh,
                                    contentDescription = "Urgente",
                                    tint = CmykMagenta,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "URGENTE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CmykMagenta,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                StatusPill(status = status)
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = order.clientName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = order.itemsSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${Formatters.formatSqm(order.totalSqm)} · ${order.emailNotificationCount} avisos",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!order.dueDateLabel.isNullOrBlank()) {
                        Text(
                            text = "Entrega: ${order.dueDateLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CmykYellow
                        )
                    }
                }
                Text(
                    text = Formatters.formatArs(order.totalArs),
                    style = MonoMetricMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (nextStatus != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = order.clientEmail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onAdvanceNext(nextStatus) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = nextStatus.accentColor().copy(alpha = 0.2f),
                            contentColor = nextStatus.accentColor()
                        ),
                        modifier = Modifier.testTag("advance_order_${order.orderNumber}")
                    ) {
                        Text(
                            text = "Pasar a ${nextStatus.label}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderDetailView(
    order: PrintOrder,
    autoEmailEnabled: Boolean,
    onBack: () -> Unit,
    onStatusSelected: (OrderStatus) -> Unit,
    onResendEmail: () -> Unit,
    onSaveMetadata: (OrderPriority, String, String) -> Unit,
    onDelete: () -> Unit
) {
    val currentStatus = order.statusEnum()
    var priority by remember(order.id, order.priority) { mutableStateOf(order.priorityEnum()) }
    var dueDate by remember(order.id, order.dueDateLabel) { mutableStateOf(order.dueDateLabel.orEmpty()) }
    var notes by remember(order.id, order.notes) { mutableStateOf(order.notes.orEmpty()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver a pedidos")
                }
                Column {
                    Text(order.orderNumber, style = MaterialTheme.typography.titleLarge, color = CmykCyan)
                    Text(Formatters.formatDate(order.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = { showDeleteConfirm = true }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar pedido", tint = MaterialTheme.colorScheme.error)
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cliente", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StatusPill(currentStatus)
                }
                Text(order.clientName, style = MaterialTheme.typography.titleMedium)
                Text("${order.clientEmail} · ${order.clientPhone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Notificaciones por correo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${order.emailNotificationCount} borradores generados" +
                                (order.lastEmailNotifiedStatus?.takeIf { it.isNotBlank() }?.let { " · Último: ${OrderStatus.fromWire(it).label}" } ?: ""),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    OutlinedButton(onClick = onResendEmail) {
                        Icon(Icons.Rounded.MarkEmailRead, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Enviar Email")
                    }
                }
            }
        }

        if (!currentStatus.isTerminal) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (autoEmailEnabled) "Cambiar estado (abre borrador de correo automático)" else "Cambiar estado de producción",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OrderStatus.entries.forEach { st ->
                            FilterChip(
                                selected = st == currentStatus,
                                onClick = { if (st != currentStatus) onStatusSelected(st) },
                                label = { Text(st.label) }
                            )
                        }
                    }
                }
            }
        }

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Detalle de piezas (${Formatters.formatSqm(order.totalSqm)})", style = MaterialTheme.typography.titleSmall)
                order.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.quantity}× ${item.materialName}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${Formatters.formatDimensions(item.widthCm, item.heightCm)} · ${Formatters.formatSqm(item.areaSqm)} · ${item.extrasLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(Formatters.formatArs(item.lineTotalArs), style = MaterialTheme.typography.labelLarge)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                if (order.discountArs > 0) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Descuento", style = MaterialTheme.typography.bodySmall, color = CmykEmerald)
                        Text("- ${Formatters.formatArs(order.discountArs)}", style = MaterialTheme.typography.bodySmall, color = CmykEmerald)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total Cliente (ARS)", style = MaterialTheme.typography.titleMedium)
                    Text(Formatters.formatArs(order.totalArs), style = MonoMetricMedium, color = CmykCyan)
                }
            }
        }

        if (!currentStatus.isTerminal) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Producción y entrega", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OrderPriority.entries.forEach { p ->
                            FilterChip(
                                selected = priority == p,
                                onClick = { priority = p },
                                label = { Text(p.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it },
                        label = { Text("Fecha estimada de entrega") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notas de taller") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSaveMetadata(priority, dueDate, notes) },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Guardar notas")
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Eliminar pedido ${order.orderNumber}?") },
            text = { Text("Esta acción eliminará el registro del pedido de forma permanente.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancelar") }
            }
        )
    }
}
