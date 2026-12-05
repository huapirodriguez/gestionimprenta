package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.EmailDraftHelper
import com.example.data.ExtraPricingType
import com.example.data.MaterialCategory
import com.example.data.MaterialRate
import com.example.data.OrderStatus
import com.example.data.PrintOrder
import com.example.data.QuoteDraftLine
import com.example.data.QuoteExtra
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Taller CMYK", appName)
  }

  @Test
  fun `quote draft calculates sqm and extras in ARS accurately`() {
    val material = MaterialRate(
      id = "mat_lona",
      name = "Lona Frontlight 13oz",
      category = MaterialCategory.LONA.wireKey,
      pricePerSqmArs = 20000.0,
      minBillableSqm = 1.0,
      maxRollWidthCm = 320L
    )
    val ojales = QuoteExtra(
      id = "ext_ojales",
      name = "Ojales metálicos",
      pricingType = ExtraPricingType.PER_UNIT.wireKey,
      priceArs = 500.0
    )
    val laminado = QuoteExtra(
      id = "ext_lam",
      name = "Laminado UV",
      pricingType = ExtraPricingType.PER_SQM.wireKey,
      priceArs = 4000.0
    )
    val line = QuoteDraftLine(
      localId = "l1",
      material = material,
      widthCm = 200.0,
      heightCm = 150.0,
      quantity = 2,
      selectedExtras = listOf(ojales, laminado),
      extraUnitsOverride = 10
    )

    // 2.0m * 1.5m * 2 = 6.0 m²
    assertEquals(6.0, line.rawAreaSqm, 0.001)
    assertEquals(6.0, line.billableAreaSqm, 0.001)
    // Material: 6.0 * 20000 = 120000
    assertEquals(120000.0, line.materialSubtotalArs, 0.001)
    // Extras: (10 * 500) + (6.0 * 4000) = 5000 + 24000 = 29000
    assertEquals(29000.0, line.extrasTotalArs, 0.001)
    assertEquals(149000.0, line.lineTotalArs, 0.001)
  }

  @Test
  fun `email draft helper generates status tailored message`() {
    val order = PrintOrder(
      id = "ord_1",
      orderNumber = "PED-2026-0001",
      clientName = "Juan Perez",
      clientEmail = "juan@example.com",
      itemsSummary = "2x Lona Frontlight",
      totalSqm = 6.0,
      totalArs = 149000.0
    )
    val draft = EmailDraftHelper.buildStatusChangeDraft(order, OrderStatus.TERMINADO)
    assertEquals("juan@example.com", draft.recipientEmail)
    assertTrue(draft.subject.contains("PED-2026-0001"))
    assertTrue(draft.subject.contains("Terminado"))
    assertTrue(draft.body.contains("Juan"))
  }
}
