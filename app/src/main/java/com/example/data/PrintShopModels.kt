package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

enum class MaterialCategory(val wireKey: String, val label: String) {
    VINILO("vinilo", "Vinilo"),
    LONA("lona", "Lona"),
    BANDERA("bandera", "Bandera");

    companion object {
        fun fromWire(raw: String?): MaterialCategory =
            entries.firstOrNull { it.wireKey == raw?.lowercase() } ?: VINILO
    }
}

enum class ExtraPricingType(val wireKey: String, val label: String, val shortUnit: String) {
    PER_SQM("per_sqm", "Por m²", "/m²"),
    PER_UNIT("per_unit", "Por unidad", "/u"),
    FIXED("fixed", "Monto fijo", "fijo");

    companion object {
        fun fromWire(raw: String?): ExtraPricingType =
            entries.firstOrNull { it.wireKey == raw?.lowercase() } ?: FIXED
    }
}

enum class OrderStatus(val wireKey: String, val label: String, val isTerminal: Boolean = false) {
    PENDIENTE("pendiente", "Pendiente"),
    DISENO("diseno", "En Diseño"),
    IMPRESION("impresion", "En Impresión"),
    TERMINADO("terminado", "Terminado"),
    ENTREGADO("entregado", "Entregado", isTerminal = true),
    CANCELADO("cancelado", "Cancelado", isTerminal = true);

    fun nextRecommended(): OrderStatus? = when (this) {
        PENDIENTE -> DISENO
        DISENO -> IMPRESION
        IMPRESION -> TERMINADO
        TERMINADO -> ENTREGADO
        ENTREGADO, CANCELADO -> null
    }

    companion object {
        fun fromWire(raw: String?): OrderStatus =
            entries.firstOrNull { it.wireKey == raw?.lowercase() } ?: PENDIENTE
    }
}

enum class OrderPriority(val wireKey: String, val label: String) {
    NORMAL("normal", "Normal"),
    URGENTE("urgente", "Urgente");

    companion object {
        fun fromWire(raw: String?): OrderPriority =
            entries.firstOrNull { it.wireKey == raw?.lowercase() } ?: NORMAL
    }
}

@Keep
@IgnoreExtraProperties
data class MaterialRate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = MaterialCategory.VINILO.wireKey,
    val pricePerSqmArs: Double = 0.0,
    val minBillableSqm: Double = 0.5,
    val maxRollWidthCm: Long = 152L,
    val active: Boolean = true,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): MaterialCategory = MaterialCategory.fromWire(category)
}

@Keep
@IgnoreExtraProperties
data class QuoteExtra(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val pricingType: String = ExtraPricingType.FIXED.wireKey,
    val priceArs: Double = 0.0,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun pricingTypeEnum(): ExtraPricingType = ExtraPricingType.fromWire(pricingType)
}

@Keep
@IgnoreExtraProperties
data class Client(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val phone: String = "",
    val email: String = "",
    val notes: String? = null,
    val ordersCount: Long = 0L,
    val totalSpentArs: Double = 0.0,
    val lastOrderAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val fullName: String
        get() = listOf(firstName.trim(), lastName.trim()).filter { it.isNotEmpty() }.joinToString(" ")
}

@Keep
@IgnoreExtraProperties
data class OrderLineItem(
    val materialName: String = "",
    val category: String = MaterialCategory.VINILO.wireKey,
    val widthCm: Double = 0.0,
    val heightCm: Double = 0.0,
    val quantity: Long = 1L,
    val areaSqm: Double = 0.0,
    val unitPricePerSqmArs: Double = 0.0,
    val extrasLabel: String = "",
    val extrasTotalArs: Double = 0.0,
    val lineTotalArs: Double = 0.0
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "materialName" to materialName,
        "category" to category,
        "widthCm" to widthCm,
        "heightCm" to heightCm,
        "quantity" to quantity,
        "areaSqm" to areaSqm,
        "unitPricePerSqmArs" to unitPricePerSqmArs,
        "extrasLabel" to extrasLabel,
        "extrasTotalArs" to extrasTotalArs,
        "lineTotalArs" to lineTotalArs
    )
}

@Keep
@IgnoreExtraProperties
data class PrintOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderNumber: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val clientEmail: String = "",
    val clientPhone: String = "",
    val status: String = OrderStatus.PENDIENTE.wireKey,
    val priority: String = OrderPriority.NORMAL.wireKey,
    val primaryCategory: String = MaterialCategory.VINILO.wireKey,
    val itemsSummary: String = "",
    val items: List<OrderLineItem> = emptyList(),
    val totalSqm: Double = 0.0,
    val subtotalArs: Double = 0.0,
    val discountArs: Double = 0.0,
    val totalArs: Double = 0.0,
    val yearMonth: String = "",
    val dueDateLabel: String? = null,
    val notes: String? = null,
    val lastEmailNotifiedStatus: String? = null,
    val emailNotificationCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): OrderStatus = OrderStatus.fromWire(status)
    fun priorityEnum(): OrderPriority = OrderPriority.fromWire(priority)
}

data class QuoteDraftLine(
    val localId: String,
    val material: MaterialRate,
    val widthCm: Double,
    val heightCm: Double,
    val quantity: Int,
    val selectedExtras: List<QuoteExtra>,
    val extraUnitsOverride: Int = quantity
) {
    val rawAreaSqm: Double
        get() = ((widthCm / 100.0) * (heightCm / 100.0)) * quantity.coerceAtLeast(1)

    val billableAreaSqm: Double
        get() = max(rawAreaSqm, material.minBillableSqm)

    val materialSubtotalArs: Double
        get() = billableAreaSqm * material.pricePerSqmArs

    val extrasTotalArs: Double
        get() = selectedExtras.sumOf { extra ->
            when (extra.pricingTypeEnum()) {
                ExtraPricingType.PER_SQM -> extra.priceArs * billableAreaSqm
                ExtraPricingType.PER_UNIT -> extra.priceArs * extraUnitsOverride.coerceAtLeast(1)
                ExtraPricingType.FIXED -> extra.priceArs
            }
        }

    val lineTotalArs: Double
        get() = materialSubtotalArs + extrasTotalArs

    fun toOrderLineItem(): OrderLineItem {
        val extrasNames = if (selectedExtras.isEmpty()) "Sin adicionales" else selectedExtras.joinToString(", ") { it.name }
        return OrderLineItem(
            materialName = material.name,
            category = material.category,
            widthCm = widthCm,
            heightCm = heightCm,
            quantity = quantity.toLong(),
            areaSqm = ((billableAreaSqm * 100.0).toLong() / 100.0),
            unitPricePerSqmArs = material.pricePerSqmArs,
            extrasLabel = extrasNames,
            extrasTotalArs = extrasTotalArs,
            lineTotalArs = lineTotalArs
        )
    }
}

data class CategoryBreakdown(
    val category: MaterialCategory,
    val revenueArs: Double,
    val totalSqm: Double,
    val itemCount: Int
)

data class MonthlyReportSummary(
    val yearMonth: String,
    val totalRevenueArs: Double,
    val ordersCount: Int,
    val activeOrdersCount: Int,
    val cancelledCount: Int,
    val averageTicketArs: Double,
    val totalSqmPrinted: Double,
    val categoryBreakdown: List<CategoryBreakdown>,
    val topClients: List<Pair<String, Double>>
)

object Formatters {
    private val arsLocale = Locale("es", "AR")

    fun formatArs(amount: Double): String {
        val nf = NumberFormat.getNumberInstance(arsLocale).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 0
        }
        return "$ ${nf.format(amount)}"
    }

    fun formatSqm(sqm: Double): String = String.format(arsLocale, "%.2f m²", sqm)

    fun formatDimensions(widthCm: Double, heightCm: Double): String {
        val w = if (widthCm % 1.0 == 0.0) widthCm.toInt().toString() else String.format(arsLocale, "%.1f", widthCm)
        val h = if (heightCm % 1.0 == 0.0) heightCm.toInt().toString() else String.format(arsLocale, "%.1f", heightCm)
        return "${w}×${h} cm"
    }

    fun formatDate(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: Date()
        return SimpleDateFormat("dd/MM/yyyy HH:mm", arsLocale).format(date)
    }

    fun currentYearMonth(): String {
        return SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    }

    fun formatYearMonthLabel(yearMonth: String): String {
        return try {
            val parsed = SimpleDateFormat("yyyy-MM", Locale.US).parse(yearMonth)
            if (parsed != null) {
                SimpleDateFormat("MMMM yyyy", arsLocale).format(parsed)
                    .replaceFirstChar { it.titlecase(arsLocale) }
            } else yearMonth
        } catch (_: Exception) {
            yearMonth
        }
    }
}
