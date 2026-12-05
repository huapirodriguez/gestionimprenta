package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AiQuoteSuggestion
import com.example.data.Formatters
import com.example.ui.ChatUiMessage
import com.example.ui.theme.CmykCyan
import com.example.ui.theme.CmykMagenta
import com.example.ui.theme.CmykYellow

@Composable
fun AiAgentScreen(
    messages: List<ChatUiMessage>,
    streamingText: String?,
    isBusy: Boolean,
    onSendChat: (String) -> Unit,
    onGenerateStructuredQuote: (String) -> Unit,
    onApplyQuoteSuggestion: (AiQuoteSuggestion) -> Unit,
    modifier: Modifier = Modifier
) {
    var input by remember { mutableStateOf("") }
    var quoteMode by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, streamingText) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header + Quick Prompt Chips
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CmykCyan.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CmykCyan, modifier = Modifier.size(20.dp))
                }
                Column {
                    Text("Agente IA del Taller", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Cotiza por m², prioriza pedidos y optimiza el flujo diario",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = quoteMode,
                    onClick = { quoteMode = !quoteMode },
                    leadingIcon = { Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (quoteMode) "Modo Cotización IA: ACTIVO" else "Cotizar desde texto") },
                    modifier = Modifier.testTag("ai_quote_mode_chip")
                )
                AssistChip(
                    onClick = {
                        quoteMode = false
                        onSendChat("Analizá los pedidos activos y armá el orden óptimo de impresión para hoy agrupando por material y ancho de rollo.")
                    },
                    enabled = !isBusy,
                    leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Optimizar cola de hoy") }
                )
                AssistChip(
                    onClick = {
                        quoteMode = false
                        onSendChat("¿Qué insumos o materiales debemos revisar hoy según los pedidos pendientes y urgentes?")
                    },
                    enabled = !isBusy,
                    label = { Text("Revisar prioridades") }
                )
            }
        }

        // Chat Feed
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                AiChatBubble(
                    message = msg,
                    onApplyQuoteSuggestion = onApplyQuoteSuggestion
                )
            }

            if (streamingText != null) {
                item(key = "streaming_bubble") {
                    AiChatBubble(
                        message = ChatUiMessage(
                            isUser = false,
                            text = streamingText.ifEmpty { "Analizando taller..." }
                        ),
                        onApplyQuoteSuggestion = onApplyQuoteSuggestion
                    )
                }
            } else if (isBusy) {
                item(key = "ai_loading") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Procesando con IA...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Input Composer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = {
                        Text(
                            if (quoteMode) "Ej: 2 lonas frontlight de 3x1.5m con ojales para Juan"
                            else "Escribí tu consulta o pedido para el taller..."
                        )
                    },
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_prompt_input")
                )
                IconButton(
                    onClick = {
                        val text = input.trim()
                        if (text.isNotEmpty() && !isBusy) {
                            input = ""
                            if (quoteMode) {
                                onGenerateStructuredQuote(text)
                            } else {
                                onSendChat(text)
                            }
                        }
                    },
                    enabled = input.isNotBlank() && !isBusy,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (quoteMode) CmykMagenta else CmykCyan,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ai_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar al agente IA")
                }
            }
        }
    }
}

@Composable
private fun AiChatBubble(
    message: ChatUiMessage,
    onApplyQuoteSuggestion: (AiQuoteSuggestion) -> Unit
) {
    val alignment = if (message.isUser) Alignment.End else Alignment.Start
    val bgColor = when {
        message.isError -> MaterialTheme.colorScheme.errorContainer
        message.isUser -> CmykCyan.copy(alpha = 0.18f)
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        message.isError -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
        message.isUser -> CmykCyan.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 460.dp),
            shape = RoundedCornerShape(18.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (message.isError) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onSurface
                )

                val suggestion = message.quoteSuggestion
                if (suggestion != null) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, CmykYellow.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Presupuesto Estructurado IA",
                                style = MaterialTheme.typography.labelMedium,
                                color = CmykYellow,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${suggestion.quantity}× ${suggestion.materialName}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Medidas: ${Formatters.formatDimensions(suggestion.widthCm, suggestion.heightCm)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (suggestion.extraNames.isNotEmpty()) {
                                Text(
                                    text = "Adicionales: ${suggestion.extraNames.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CmykMagenta
                                )
                            }
                            if (!suggestion.suggestedClientName.isNullOrBlank()) {
                                Text(
                                    text = "Cliente sugerido: ${suggestion.suggestedClientName}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = { onApplyQuoteSuggestion(suggestion) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apply_ai_quote_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = CmykCyan)
                            ) {
                                Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Cargar en Cotizador")
                            }
                        }
                    }
                }
            }
        }
    }
}
