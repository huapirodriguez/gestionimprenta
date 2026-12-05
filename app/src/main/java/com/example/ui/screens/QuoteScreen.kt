package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.Client
import com.example.data.EmailDraftHelper
import com.example.data.ExtraPricingType
import com.example.data.Formatters
import com.example.data.MaterialCategory
import com.example.data.MaterialRate
import com.example.data.OrderPriority
import com.example.data.QuoteDraftLine
import com.example.data.QuoteExtra
import com.example.ui.DataUiState
import com.example.ui.PrintShopViewModel
import com.example.ui.QuoteCalculatorState
import com.example.ui.theme.CmykCyan
import com.example.ui.theme.CmykEmerald
import com.example.ui.theme.CmykMagenta
import com.example.ui.theme.CmykYellow
import com.example.ui.theme.MonoMetricMedium
import com.example.ui.theme.MonoPriceLarge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuoteScreen(
    calcState: QuoteCalculatorState,
    materialsState: DataUiState<List<MaterialRate>>,
    extrasState: DataUiState<List<QuoteExtra>>,
    clientsState: DataUiState<List<Client>>,
    isSavingOrder: Boolean,
    viewModel: PrintShopViewModel,
    modifier: Modifier = Modifier
) {
    var modeIndex by remember { mutableIntStateOf(0) } // 0 = Cotizador Cliente, 1 = Tarifario y Extras
    val materials = (materialsState as? DataUiState.Success)?.data.orEmpty()
    val extras = (extrasState as? DataUiState.Success)?.data.orEmpty()
    val clients = (clientsState as? DataUiState.Success)?.data.orEmpty()

    var showNewClientDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Mostrador y Tarifas (ARS)",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = modeIndex == 0,
                    onClick = { modeIndex = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("tab_quote_calculator")
                ) {
                    Text("Calculadora m²")
                }
                SegmentedButton(
                    selected = modeIndex == 1,
                    onClick = { modeIndex = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("tab_quote_tariffs")
                ) {
                    Text("Tarifario (${materials.size})")
                }
            }
        }

        if (modeIndex == 0) {
            CalculatorContent(
                calcState = calcState,
                materials = materials,
                extras = extras,
                clients = clients,
                isSavingOrder = isSavingOrder,
                viewModel = viewModel,
                onOpenNewClient = { showNewClientDialog = true }
            )
        } else {
            TariffsManagementContent(
                materials = materials,
                extras = extras,
                onSaveMaterial = viewModel::saveMaterial,
                onDeleteMaterial = viewModel::deleteMaterial,
                onSaveExtra = viewModel::saveExtra,
                onDeleteExtra = viewModel::deleteExtra
            )
        }
    }

    if (showNewClientDialog) {
        ClientEditorDialog(
            initialClient = null,
            onDismiss = { showNewClientDialog = false },
            onSave = { newClient ->
                viewModel.saveClient(newClient, autoSelectInQuote = true)
                showNewClientDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalculatorContent(
    calcState: QuoteCalculatorState,
    materials: List<MaterialRate>,
    extras: List<QuoteExtra>,
    clients: List<Client>,
    isSavingOrder: Boolean,
    viewModel: PrintShopViewModel,
    onOpenNewClient: () -> Unit
) {
    val context = LocalContext.current
    val activeMaterials = remember(materials, calcState.selectedCategory) {
        materials.filter { it.active && it.categoryEnum() == calcState.selectedCategory }
    }
    val previewLine = remember(calcState, materials, extras) {
        viewModel.currentPreviewLine(materials, extras)
    }
    val activeExtras = remember(extras) { extras.filter { it.active } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Category & Material Selector
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("1. Elegí el material por m²", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MaterialCategory.entries.forEach { cat ->
                            val selected = calcState.selectedCategory == cat
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.selectCategory(cat) },
                                label = { Text(cat.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (activeMaterials.isEmpty()) {
                        Text(
                            text = "No hay materiales activos en ${calcState.selectedCategory.label}. Agregalos en la pestaña Tarifario.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            activeMaterials.forEach { mat ->
                                val isSelected = (previewLine?.material?.id == mat.id)
                                val accent = mat.categoryEnum().accentColor()
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                    ),
                                    modifier = Modifier
                                        .clickable { viewModel.selectMaterial(mat) }
                                        .testTag("select_material_${mat.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = mat.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${Formatters.formatArs(mat.pricePerSqmArs)} / m²",
                                            style = MonoMetricMedium,
                                            color = accent
                                        )
                                        Text(
                                            text = "Rollo máx ${mat.maxRollWidthCm} cm · Mín ${mat.minBillableSqm} m²",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Dimensions, Quantity & Extras
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("2. Medidas y adicionales", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = !calcState.useMetersUnit,
                                onClick = { viewModel.toggleUnitMode(false) },
                                label = { Text("cm") }
                            )
                            FilterChip(
                                selected = calcState.useMetersUnit,
                                onClick = { viewModel.toggleUnitMode(true) },
                                label = { Text("m") }
                            )
                        }
                    }

                    val unitLabel = if (calcState.useMetersUnit) "m" else "cm"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = calcState.widthInput,
                            onValueChange = viewModel::updateWidthInput,
                            label = { Text("Ancho ($unitLabel)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quote_width_input")
                        )
                        OutlinedTextField(
                            value = calcState.heightInput,
                            onValueChange = viewModel::updateHeightInput,
                            label = { Text("Alto ($unitLabel)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quote_height_input")
                        )
                        OutlinedTextField(
                            value = calcState.quantityInput,
                            onValueChange = viewModel::updateQuantityInput,
                            label = { Text("Cant.") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(0.75f)
                                .testTag("quote_quantity_input")
                        )
                    }

                    // Roll width check warning
                    if (previewLine != null) {
                        val maxRoll = previewLine.material.maxRollWidthCm.toDouble()
                        if (previewLine.widthCm > maxRoll && previewLine.heightCm > maxRoll) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CmykYellow.copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = CmykYellow, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Ambas medidas superan el rollo de ${previewLine.material.maxRollWidthCm} cm; requerirá paños/unión.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CmykYellow
                                    )
                                }
                            }
                        }
                    }

                    if (activeExtras.isNotEmpty()) {
                        Text("Terminaciones y extras:", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            activeExtras.forEach { extra ->
                                val selected = extra.id in calcState.selectedExtraIds
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.toggleExtraSelection(extra.id) },
                                    label = {
                                        Text("${extra.name} (${Formatters.formatArs(extra.priceArs)}${extra.pricingTypeEnum().shortUnit})")
                                    }
                                )
                            }
                        }
                        val hasPerUnitExtra = activeExtras.any {
                            it.id in calcState.selectedExtraIds && it.pricingTypeEnum() == ExtraPricingType.PER_UNIT
                        }
                        if (hasPerUnitExtra) {
                            OutlinedTextField(
                                value = calcState.extraUnitsInput,
                                onValueChange = viewModel::updateExtraUnitsInput,
                                label = { Text("Cantidad de unidades para extras /u (ej. total de ojales)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // 3. Live Client Price Card
        if (previewLine != null) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, CmykCyan.copy(alpha = 0.7f))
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
                            Text("Cálculo para Cliente", style = MaterialTheme.typography.titleMedium, color = CmykCyan)
                            CategoryBadge(previewLine.material.categoryEnum())
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Superficie real: ${Formatters.formatSqm(previewLine.rawAreaSqm)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Facturable: ${Formatters.formatSqm(previewLine.billableAreaSqm)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Material (${Formatters.formatArs(previewLine.material.pricePerSqmArs)}/m²)", style = MaterialTheme.typography.bodySmall)
                            Text(Formatters.formatArs(previewLine.materialSubtotalArs), style = MaterialTheme.typography.labelLarge)
                        }
                        if (previewLine.extrasTotalArs > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Adicionales", style = MaterialTheme.typography.bodySmall)
                                Text(Formatters.formatArs(previewLine.extrasTotalArs), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Precio Ítem", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = Formatters.formatArs(previewLine.lineTotalArs),
                                style = MonoPriceLarge,
                                color = CmykCyan,
                                modifier = Modifier.testTag("live_item_price_ars")
                            )
                        }
                        Button(
                            onClick = viewModel::addCurrentLineToQuote,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("add_item_to_quote_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Agregar ítem al presupuesto")
                        }
                    }
                }
            }
        }

        // 4. Multi-Item Quote Summary & Client Checkout
        val effectiveLines = calcState.draftLines.ifEmpty { listOfNotNull(previewLine) }
        if (effectiveLines.isNotEmpty()) {
            val subtotal = effectiveLines.sumOf { it.lineTotalArs }
            val discount = calcState.discountArsInput.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, subtotal) ?: 0.0
            val finalTotal = (subtotal - discount).coerceAtLeast(0.0)
            val selectedClient = clients.firstOrNull { it.id == calcState.selectedClientId }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, CmykMagenta.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (calcState.draftLines.isEmpty()) "3. Confirmar presupuesto actual"
                                else "3. Presupuesto (${calcState.draftLines.size} ítems)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (calcState.draftLines.isNotEmpty()) {
                                TextButton(onClick = viewModel::clearQuoteDraft) {
                                    Text("Limpiar")
                                }
                            }
                        }

                        calcState.draftLines.forEach { line ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${line.quantity}× ${line.material.name} (${Formatters.formatDimensions(line.widthCm, line.heightCm)})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${Formatters.formatSqm(line.billableAreaSqm)} · ${Formatters.formatArs(line.lineTotalArs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CmykCyan
                                    )
                                }
                                IconButton(onClick = { viewModel.removeDraftLine(line.localId) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Quitar ítem")
                                }
                            }
                        }

                        // Client Picker
                        ClientDropdownSelector(
                            clients = clients,
                            selectedClient = selectedClient,
                            onSelectClient = { viewModel.selectClientForQuote(it.id) },
                            onCreateNewClient = onOpenNewClient
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = calcState.discountArsInput,
                                onValueChange = viewModel::updateDiscountInput,
                                label = { Text("Descuento ARS") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = calcState.dueDateLabel,
                                onValueChange = viewModel::updateDueDateLabel,
                                label = { Text("Entrega (ej. Viernes 17h)") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Prioridad:", style = MaterialTheme.typography.labelLarge)
                            OrderPriority.entries.forEach { p ->
                                FilterChip(
                                    selected = calcState.priority == p,
                                    onClick = { viewModel.updatePriority(p) },
                                    label = { Text(p.label) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = calcState.notes,
                            onValueChange = viewModel::updateOrderNotes,
                            label = { Text("Observaciones de diseño o entrega") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Total Presupuesto", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = Formatters.formatArs(finalTotal),
                                style = MonoPriceLarge,
                                color = CmykEmerald
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val summaryBody = buildString {
                                        appendLine("Presupuesto Taller CMYK")
                                        selectedClient?.let { appendLine("Cliente: ${it.fullName}") }
                                        appendLine()
                                        effectiveLines.forEach { line ->
                                            appendLine("• ${line.quantity}x ${line.material.name} (${Formatters.formatDimensions(line.widthCm, line.heightCm)}) - ${Formatters.formatSqm(line.billableAreaSqm)}: ${Formatters.formatArs(line.lineTotalArs)}")
                                        }
                                        if (discount > 0) appendLine("Descuento: -${Formatters.formatArs(discount)}")
                                        appendLine("\nTOTAL: ${Formatters.formatArs(finalTotal)}")
                                    }
                                    EmailDraftHelper.launchGenericShare(context, "Presupuesto Taller CMYK", summaryBody)
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Compartir")
                            }

                            Button(
                                onClick = { viewModel.confirmQuoteAsOrder(alsoSendEmailConfirmation = true) },
                                enabled = !isSavingOrder,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .testTag("confirm_order_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = CmykCyan, contentColor = MaterialTheme.colorScheme.onPrimary)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(if (isSavingOrder) "Guardando..." else "Crear Pedido")
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}

@Composable
private fun ClientDropdownSelector(
    clients: List<Client>,
    selectedClient: Client?,
    onSelectClient: (Client) -> Unit,
    onCreateNewClient: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f)) {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("select_client_dropdown_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = selectedClient?.let { "${it.fullName} (${it.email})" } ?: "Seleccionar cliente *",
                    maxLines = 1
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                if (clients.isEmpty()) {
                    DropdownMenuItem(
                        text = { Text("No hay clientes aún — creá uno") },
                        onClick = {
                            expanded = false
                            onCreateNewClient()
                        }
                    )
                } else {
                    clients.forEach { client ->
                        DropdownMenuItem(
                            text = { Text("${client.fullName} · ${client.phone}") },
                            onClick = {
                                onSelectClient(client)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
        OutlinedButton(
            onClick = onCreateNewClient,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("quick_new_client_button")
        ) {
            Icon(Icons.Rounded.PersonAdd, contentDescription = "Nuevo cliente", modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun TariffsManagementContent(
    materials: List<MaterialRate>,
    extras: List<QuoteExtra>,
    onSaveMaterial: (MaterialRate) -> Unit,
    onDeleteMaterial: (String) -> Unit,
    onSaveExtra: (QuoteExtra) -> Unit,
    onDeleteExtra: (String) -> Unit
) {
    var editingMaterial by remember { mutableStateOf<MaterialRate?>(null) }
    var showMaterialDialog by remember { mutableStateOf(false) }
    var editingExtra by remember { mutableStateOf<QuoteExtra?>(null) }
    var showExtraDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Precios por m² (Vinilos, Lonas, Banderas)", style = MaterialTheme.typography.titleMedium)
                    Text("Cargá tus costos y márgenes propios en ARS", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = {
                        editingMaterial = null
                        showMaterialDialog = true
                    },
                    modifier = Modifier.testTag("add_material_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Material")
                }
            }
        }

        items(materials.size) { index ->
            val mat = materials[index]
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CategoryBadge(mat.categoryEnum())
                            Text(mat.name, style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = "${Formatters.formatArs(mat.pricePerSqmArs)}/m² · Mín ${mat.minBillableSqm} m² · Rollo ${mat.maxRollWidthCm} cm",
                            style = MaterialTheme.typography.labelMedium,
                            color = CmykCyan
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            editingMaterial = mat
                            showMaterialDialog = true
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Editar material")
                        }
                        IconButton(onClick = { onDeleteMaterial(mat.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar material", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = CmykMagenta)
                    Text("Adicionales y Terminaciones", style = MaterialTheme.typography.titleMedium)
                }
                OutlinedButton(
                    onClick = {
                        editingExtra = null
                        showExtraDialog = true
                    }
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Extra")
                }
            }
        }

        items(extras.size) { index ->
            val ext = extras[index]
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ext.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${Formatters.formatArs(ext.priceArs)} (${ext.pricingTypeEnum().label})",
                            style = MaterialTheme.typography.labelMedium,
                            color = CmykMagenta
                        )
                    }
                    Row {
                        IconButton(onClick = {
                            editingExtra = ext
                            showExtraDialog = true
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Editar extra")
                        }
                        IconButton(onClick = { onDeleteExtra(ext.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar extra", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }

    if (showMaterialDialog) {
        MaterialEditorDialog(
            initial = editingMaterial,
            onDismiss = { showMaterialDialog = false },
            onSave = {
                onSaveMaterial(it)
                showMaterialDialog = false
            }
        )
    }

    if (showExtraDialog) {
        ExtraEditorDialog(
            initial = editingExtra,
            onDismiss = { showExtraDialog = false },
            onSave = {
                onSaveExtra(it)
                showExtraDialog = false
            }
        )
    }
}

@Composable
private fun MaterialEditorDialog(
    initial: MaterialRate?,
    onDismiss: () -> Unit,
    onSave: (MaterialRate) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var category by remember(initial) { mutableStateOf(initial?.categoryEnum() ?: MaterialCategory.VINILO) }
    var priceStr by remember(initial) { mutableStateOf(initial?.pricePerSqmArs?.toInt()?.toString() ?: "18000") }
    var minSqmStr by remember(initial) { mutableStateOf(initial?.minBillableSqm?.toString() ?: "0.5") }
    var rollWidthStr by remember(initial) { mutableStateOf(initial?.maxRollWidthCm?.toString() ?: "152") }
    var active by remember(initial) { mutableStateOf(initial?.active ?: true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nuevo Material" else "Editar Material") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre del material *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MaterialCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = priceStr,
                    onValueChange = { priceStr = it },
                    label = { Text("Precio por m² (ARS) *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minSqmStr,
                        onValueChange = { minSqmStr = it },
                        label = { Text("Mín m²") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rollWidthStr,
                        onValueChange = { rollWidthStr = it },
                        label = { Text("Rollo máx (cm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Disponible para cotizar")
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val p = priceStr.replace(',', '.').toDoubleOrNull()
                val min = minSqmStr.replace(',', '.').toDoubleOrNull() ?: 0.5
                val roll = rollWidthStr.toLongOrNull() ?: 150L
                when {
                    name.trim().isEmpty() -> errorMsg = "Ingresá el nombre."
                    p == null || p <= 0 -> errorMsg = "Ingresá un precio por m² válido."
                    roll !in 10..1000 -> errorMsg = "Rollo máximo debe ser entre 10 y 1000 cm."
                    else -> onSave(
                        (initial ?: MaterialRate()).copy(
                            name = name.trim(),
                            category = category.wireKey,
                            pricePerSqmArs = p,
                            minBillableSqm = min.coerceIn(0.0, 100.0),
                            maxRollWidthCm = roll,
                            active = active
                        )
                    )
                }
            }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun ExtraEditorDialog(
    initial: QuoteExtra?,
    onDismiss: () -> Unit,
    onSave: (QuoteExtra) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var pricingType by remember(initial) { mutableStateOf(initial?.pricingTypeEnum() ?: ExtraPricingType.PER_SQM) }
    var priceStr by remember(initial) { mutableStateOf(initial?.priceArs?.toInt()?.toString() ?: "3000") }
    var active by remember(initial) { mutableStateOf(initial?.active ?: true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nuevo Adicional" else "Editar Adicional") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre del adicional *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExtraPricingType.entries.forEach { t ->
                        FilterChip(
                            selected = pricingType == t,
                            onClick = { pricingType = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = priceStr,
                    onValueChange = { priceStr = it },
                    label = { Text("Importe ARS *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Activo")
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val p = priceStr.replace(',', '.').toDoubleOrNull()
                if (name.trim().isEmpty()) {
                    errorMsg = "Ingresá el nombre."
                } else if (p == null || p < 0) {
                    errorMsg = "Ingresá un monto válido."
                } else {
                    onSave(
                        (initial ?: QuoteExtra()).copy(
                            name = name.trim(),
                            pricingType = pricingType.wireKey,
                            priceArs = p,
                            active = active
                        )
                    )
                }
            }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
