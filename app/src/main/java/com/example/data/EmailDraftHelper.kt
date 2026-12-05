package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri

data class EmailDraft(
    val recipientEmail: String,
    val recipientName: String,
    val subject: String,
    val body: String
)

sealed interface EmailLaunchResult {
    data class Launched(val draft: EmailDraft) : EmailLaunchResult
    data class NoEmailAppFound(val draft: EmailDraft) : EmailLaunchResult
}

object EmailDraftHelper {

    fun buildStatusChangeDraft(order: PrintOrder, newStatus: OrderStatus): EmailDraft {
        val firstName = order.clientName.trim().substringBefore(" ").ifBlank { "Cliente" }
        val totalFormatted = Formatters.formatArs(order.totalArs)
        val sqmFormatted = Formatters.formatSqm(order.totalSqm)

        val statusHeadline = when (newStatus) {
            OrderStatus.PENDIENTE -> "Recibimos tu pedido y está en cola de revisión"
            OrderStatus.DISENO -> "Tu trabajo pasó a etapa de Diseño y Preprensa"
            OrderStatus.IMPRESION -> "¡Buenas noticias! Tu pedido ya está en Impresión"
            OrderStatus.TERMINADO -> "¡Tu pedido está Terminado y listo para retirar!"
            OrderStatus.ENTREGADO -> "Confirmamos la entrega de tu pedido"
            OrderStatus.CANCELADO -> "Aviso sobre la cancelación de tu pedido"
        }

        val nextStepNote = when (newStatus) {
            OrderStatus.PENDIENTE -> "En breve confirmaremos archivos y fecha estimada de salida."
            OrderStatus.DISENO -> "Nuestro equipo está verificando medidas, perfiles de color y terminaciones."
            OrderStatus.IMPRESION -> "Estamos produciendo tus piezas ($sqmFormatted) en nuestro taller CMYK."
            OrderStatus.TERMINADO -> "Ya podés pasar a retirarlo por el taller o coordinar el envío."
            OrderStatus.ENTREGADO -> "Muchas gracias por confiar en Taller CMYK. ¡Te esperamos en tu próximo proyecto!"
            OrderStatus.CANCELADO -> "Si necesitás reprogramarlo o generar un nuevo presupuesto, respondé este correo."
        }

        val dueLine = order.dueDateLabel?.takeIf { it.isNotBlank() }?.let { "\nFecha estimada: $it" } ?: ""
        val subject = "[Taller CMYK] Pedido ${order.orderNumber} — ${newStatus.label}"
        val body = """
Hola $firstName,

$statusHeadline.

Detalle del pedido ${order.orderNumber}:
• Trabajo: ${order.itemsSummary}
• Superficie total: $sqmFormatted
• Total: $totalFormatted
• Estado actual: ${newStatus.label}$dueLine

$nextStepNote

Saludos cordiales,
Equipo Taller CMYK
        """.trimIndent()

        return EmailDraft(
            recipientEmail = order.clientEmail.trim(),
            recipientName = order.clientName,
            subject = subject,
            body = body
        )
    }

    fun buildMonthlyReportDraft(
        summary: MonthlyReportSummary,
        aiInsights: String?
    ): EmailDraft {
        val monthTitle = Formatters.formatYearMonthLabel(summary.yearMonth)
        val breakdownText = summary.categoryBreakdown.joinToString("\n") {
            "• ${it.category.label}: ${Formatters.formatArs(it.revenueArs)} (${Formatters.formatSqm(it.totalSqm)} · ${it.itemCount} ítems)"
        }
        val insightsBlock = aiInsights?.takeIf { it.isNotBlank() }?.let {
            "\n\nAnálisis del Agente IA:\n$it"
        } ?: ""

        val subject = "Reporte Mensual de Ventas — $monthTitle | Taller CMYK"
        val body = """
Reporte Mensual de Ventas ($monthTitle)
=========================================
• Facturación neta: ${Formatters.formatArs(summary.totalRevenueArs)}
• Pedidos válidos: ${summary.activeOrdersCount} (Cancelados: ${summary.cancelledCount})
• Ticket promedio: ${Formatters.formatArs(summary.averageTicketArs)}
• Superficie total impresa: ${Formatters.formatSqm(summary.totalSqmPrinted)}

Desglose por material:
$breakdownText$insightsBlock
        """.trimIndent()

        return EmailDraft(
            recipientEmail = "",
            recipientName = "Administración",
            subject = subject,
            body = body
        )
    }

    fun launchEmailDraft(context: Context, draft: EmailDraft): EmailLaunchResult {
        val mailtoUri = Uri.parse(
            "mailto:${Uri.encode(draft.recipientEmail)}" +
                "?subject=${Uri.encode(draft.subject)}" +
                "&body=${Uri.encode(draft.body)}"
        )
        val sendToIntent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
            putExtra(Intent.EXTRA_SUBJECT, draft.subject)
            putExtra(Intent.EXTRA_TEXT, draft.body)
            if (draft.recipientEmail.isNotBlank()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(draft.recipientEmail))
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            if (sendToIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(sendToIntent)
                EmailLaunchResult.Launched(draft)
            } else {
                EmailLaunchResult.NoEmailAppFound(draft)
            }
        } catch (_: Exception) {
            EmailLaunchResult.NoEmailAppFound(draft)
        }
    }

    fun launchGenericShare(context: Context, subject: String, body: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val chooser = Intent.createChooser(intent, "Compartir con...").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
