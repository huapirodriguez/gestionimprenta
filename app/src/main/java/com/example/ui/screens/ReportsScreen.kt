package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.EmailDraft
import com.example.data.EmailDraftHelper
import com.example.data.Formatters
import com.example.data.MonthlyReportSummary
import com.example.ui.DataUiState
import com.example.ui.theme.CmykCyan
import com.example.ui.theme.CmykEmerald
import com.example.ui.theme.CmykMagenta
import com.example.ui.theme.CmykYellow
import com.example.ui.theme.MonoMetricMedium

@Composable
fun ReportsScreen(
    summary: MonthlyReportSummary,
    availableMonths: List<String>,
    aiInsightsState: DataUiState<String>?,
    onSelectMonth: (String) -> Unit,
    onGenerateAiInsights: () -> Unit,
    onSendReportEmail: (EmailDraft) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var monthMenuOpen by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reportes Mensuales", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Ventas automatizadas en ARS y m² impresos",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    OutlinedButton(
                        onClick = { monthMenuOpen = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("report_month_selector")
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(Formatters.formatYearMonthLabel(summary.yearMonth))
                    }
                    DropdownMenu(expanded = monthMenuOpen, onDismissRequest = { monthMenuOpen = false }) {
                        availableMonths.forEach { ym ->
                            DropdownMenuItem(
                                text = { Text(Formatters.formatYearMonthLabel(ym)) },
                                onClick = {
                                    onSelectMonth(ym)
                                    monthMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // KPI Grid 2x2
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiTile(
                        title = "Facturación Neta",
                        value = Formatters.formatArs(summary.totalRevenueArs),
                        accent = CmykEmerald,
                        subtitle = "${summary.activeOrdersCount} pedidos válidos",
                        modifier = Modifier.weight(1f)
                    )
                    KpiTile(
                        title = "Ticket Promedio",
                        value = Formatters.formatArs(summary.averageTicketArs),
                        accent = CmykCyan,
                        subtitle = "Cancelados: ${summary.cancelledCount}",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiTile(
                        title = "Superficie Impresa",
                        value = Formatters.formatSqm(summary.totalSqmPrinted),
                        accent = CmykMagenta,
                        modifier = Modifier.weight(1f)
                    )
                    KpiTile(
                        title = "Total Pedidos",
                        value = summary.ordersCount.toString(),
                        accent = CmykYellow,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Native Compose Canvas CMYK Category Chart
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
                    Text("Rendimiento por Material (Vinilos · Lonas · Banderas)", style = MaterialTheme.typography.titleMedium)

                    val maxRev = summary.categoryBreakdown.maxOfOrNull { it.revenueArs }?.coerceAtLeast(1.0) ?: 1.0
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    ) {
                        val barHeight = 20.dp.toPx()
                        val gap = 14.dp.toPx()
                        summary.categoryBreakdown.forEachIndexed { idx, item ->
                            val y = idx * (barHeight + gap)
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(0f, y),
                                size = Size(size.width, barHeight),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                            )
                            val fraction = (item.revenueArs / maxRev).toFloat().coerceIn(0f, 1f)
                            if (fraction > 0f) {
                                drawRoundRect(
                                    color = item.category.accentColor(),
                                    topLeft = Offset(0f, y),
                                    size = Size((size.width * fraction).coerceAtLeast(16.dp.toPx()), barHeight),
                                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                                )
                            }
                        }
                    }

                    summary.categoryBreakdown.forEach { cat ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(cat.category.accentColor())
                                )
                                Text(cat.category.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("(${Formatters.formatSqm(cat.totalSqm)})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(Formatters.formatArs(cat.revenueArs), style = MonoMetricMedium)
                        }
                    }
                }
            }
        }

        // Top Clients of Month
        if (summary.topClients.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Principales Clientes del Mes", style = MaterialTheme.typography.titleMedium)
                        summary.topClients.forEachIndexed { idx, (name, spent) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${idx + 1}. $name", style = MaterialTheme.typography.bodyMedium)
                                Text(Formatters.formatArs(spent), style = MaterialTheme.typography.labelLarge, color = CmykCyan)
                            }
                            if (idx < summary.topClients.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            }
                        }
                    }
                }
            }
        }

        // AI Executive Insights Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, CmykCyan.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CmykCyan)
                            Text("Análisis Mensual con IA", style = MaterialTheme.typography.titleMedium)
                        }
                        Button(
                            onClick = onGenerateAiInsights,
                            enabled = aiInsightsState !is DataUiState.Loading,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("generate_monthly_ai_insights_button")
                        ) {
                            Text(if (aiInsightsState is DataUiState.Success) "Actualizar" else "Analizar")
                        }
                    }

                    when (aiInsightsState) {
                        null -> Text(
                            text = "Generá un resumen ejecutivo automático con recomendaciones comerciales basadas en las ventas de este mes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        is DataUiState.Loading -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Analizando métricas mensuales...", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        is DataUiState.Error -> ErrorBanner(aiInsightsState.message)
                        is DataUiState.Success -> {
                            Text(
                                text = aiInsightsState.data,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        // Export / Email Report Actions
        item {
            val insightsText = (aiInsightsState as? DataUiState.Success)?.data
            val draft = EmailDraftHelper.buildMonthlyReportDraft(summary, insightsText)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { EmailDraftHelper.launchGenericShare(context, draft.subject, draft.body) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Compartir")
                }
                Button(
                    onClick = { onSendReportEmail(draft) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("send_monthly_report_email_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CmykMagenta)
                ) {
                    Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Enviar por Email")
                }
            }
        }

        item { Spacer(modifier = Modifier.height(72.dp)) }
    }
}
