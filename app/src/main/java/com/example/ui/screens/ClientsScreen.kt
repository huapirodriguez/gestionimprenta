package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Client
import com.example.data.Formatters
import com.example.data.PrintOrder
import com.example.ui.DataUiState
import com.example.ui.theme.CmykCyan
import com.example.ui.theme.CmykEmerald
import com.example.ui.theme.CmykMagenta
import com.example.ui.theme.MonoMetricMedium

@Composable
fun ClientsScreen(
    clientsState: DataUiState<List<Client>>,
    ordersState: DataUiState<List<PrintOrder>>,
    onSaveClient: (Client) -> Unit,
    onStartQuoteForClient: (Client) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedClientId by remember { mutableStateOf<String?>(null) }
    var editingClient by remember { mutableStateOf<Client?>(null) }
    var showClientDialog by remember { mutableStateOf(false) }

    val allClients = (clientsState as? DataUiState.Success)?.data.orEmpty()
    val allOrders = (ordersState as? DataUiState.Success)?.data.orEmpty()
    val activeDetailClient = selectedClientId?.let { id -> allClients.firstOrNull { it.id == id } }

    if (activeDetailClient != null) {
        BackHandler { selectedClientId = null }
        val clientOrders = remember(allOrders, activeDetailClient.id) {
            allOrders.filter { it.clientId == activeDetailClient.id }
        }
        ClientDetailView(
            client = activeDetailClient,
            orders = clientOrders,
            onBack = { selectedClientId = null },
            onEdit = {
                editingClient = activeDetailClient
                showClientDialog = true
            },
            onStartQuote = { onStartQuoteForClient(activeDetailClient) }
        )
    } else {
        val filtered = remember(allClients, searchQuery) {
            val q = searchQuery.trim()
            if (q.isEmpty()) allClients
            else allClients.filter {
                it.fullName.contains(q, ignoreCase = true) ||
                    it.phone.contains(q, ignoreCase = true) ||
                    it.email.contains(q, ignoreCase = true)
            }
        }

        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        editingClient = null
                        showClientDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("clients_add_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Agregar cliente")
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
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Base de Clientes", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "Nombre, apellido, contacto e historial de compras",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Buscar por nombre, apellido, teléfono o correo...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clients_search_input")
                        )
                    }
                }

                when (clientsState) {
                    is DataUiState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(36.dp),
                                contentAlignment = Alignment.Center
                            ) { CircularProgressIndicator() }
                        }
                    }
                    is DataUiState.Error -> {
                        item { ErrorBanner(clientsState.message) }
                    }
                    is DataUiState.Success -> {
                        if (filtered.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.People,
                                    title = if (allClients.isEmpty()) "Sin clientes registrados" else "Sin resultados",
                                    description = if (allClients.isEmpty()) {
                                        "Registrá tus clientes frecuentes con teléfono y correo para agilizar presupuestos y notificaciones."
                                    } else {
                                        "No se encontraron clientes con '$searchQuery'."
                                    },
                                    actionLabel = if (allClients.isEmpty()) "Registrar Cliente" else null,
                                    onAction = if (allClients.isEmpty()) {
                                        {
                                            editingClient = null
                                            showClientDialog = true
                                        }
                                    } else null
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { client ->
                                ClientCard(
                                    client = client,
                                    onClick = { selectedClientId = client.id }
                                )
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }
    }

    if (showClientDialog) {
        ClientEditorDialog(
            initialClient = editingClient,
            onDismiss = { showClientDialog = false },
            onSave = {
                onSaveClient(it)
                showClientDialog = false
            }
        )
    }
}

@Composable
private fun ClientCard(
    client: Client,
    onClick: () -> Unit
) {
    val initials = "${client.firstName.firstOrNull()?.uppercaseChar() ?: 'C'}${client.lastName.firstOrNull()?.uppercaseChar() ?: ' '}".trim()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("client_card_${client.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(CmykCyan.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    color = CmykCyan,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(client.fullName, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${client.phone} · ${client.email}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatArs(client.totalSpentArs),
                    style = MaterialTheme.typography.labelLarge,
                    color = CmykEmerald
                )
                Text(
                    text = "${client.ordersCount} pedidos",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ClientDetailView(
    client: Client,
    orders: List<PrintOrder>,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onStartQuote: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver a clientes")
                    }
                    Text(client.fullName, style = MaterialTheme.typography.headlineSmall)
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar cliente")
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Phone, contentDescription = null, tint = CmykCyan, modifier = Modifier.size(18.dp))
                        Text(client.phone, style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Email, contentDescription = null, tint = CmykMagenta, modifier = Modifier.size(18.dp))
                        Text(client.email, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (!client.notes.isNullOrBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Text("Notas: ${client.notes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = onStartQuote,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Nuevo Presupuesto para ${client.firstName}")
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiTile(
                    title = "Total Invertido",
                    value = Formatters.formatArs(client.totalSpentArs),
                    accent = CmykEmerald,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    title = "Pedidos Totales",
                    value = client.ordersCount.toString(),
                    accent = CmykCyan,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Text("Historial de Compras (${orders.size})", style = MaterialTheme.typography.titleMedium)
        }

        if (orders.isEmpty()) {
            item {
                Text(
                    text = "Aún no hay pedidos registrados para este cliente.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(orders, key = { it.id }) { order ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(order.orderNumber, style = MaterialTheme.typography.labelMedium, color = CmykCyan)
                            StatusPill(order.statusEnum())
                        }
                        Text(order.itemsSummary, style = MaterialTheme.typography.bodyMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(Formatters.formatDate(order.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.formatArs(order.totalArs), style = MonoMetricMedium, color = CmykEmerald)
                        }
                    }
                }
            }
        }
    }
}
