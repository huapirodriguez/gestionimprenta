package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class PrintShopRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Debés iniciar sesión con Google para operar.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("La sesión activa cambió; operación cancelada.")
        }
        return uid
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    fun observeMaterials(userId: String): Flow<List<MaterialRate>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/materials"
        emitAll(
            userRoot(uid).collection("materials")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MaterialRate::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<MaterialRate> { it.category }.thenBy { it.name })
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeExtras(userId: String): Flow<List<QuoteExtra>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/extras"
        emitAll(
            userRoot(uid).collection("extras")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        QuoteExtra::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeClients(userId: String): Flow<List<Client>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/clients"
        emitAll(
            userRoot(uid).collection("clients")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Client::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.fullName.lowercase() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeOrders(userId: String): Flow<List<PrintOrder>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/orders"
        emitAll(
            userRoot(uid).collection("orders")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PrintOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun seedDefaultCatalogIfEmpty(userId: String): Result<Unit> {
        var path = "users/$userId/materials"
        return try {
            val uid = requireUserId(userId)
            val materialsCol = userRoot(uid).collection("materials")
            val extrasCol = userRoot(uid).collection("extras")

            val existingMats = materialsCol.limit(1).get().await()
            val existingExtras = extrasCol.limit(1).get().await()
            if (!existingMats.isEmpty && !existingExtras.isEmpty) {
                return Result.success(Unit)
            }

            val batch = db.batch()
            if (existingMats.isEmpty) {
                val starterMaterials = listOf(
                    Triple("mat_vinilo_mate", "Vinilo Autoadhesivo Mate", MaterialCategory.VINILO) to Triple(16500.0, 0.5, 152L),
                    Triple("mat_vinilo_micro", "Vinilo Microperforado", MaterialCategory.VINILO) to Triple(22800.0, 0.5, 137L),
                    Triple("mat_vinilo_transp", "Vinilo Transparente UV", MaterialCategory.VINILO) to Triple(19400.0, 0.5, 152L),
                    Triple("mat_lona_front", "Lona Frontlight 13oz", MaterialCategory.LONA) to Triple(18900.0, 1.0, 320L),
                    Triple("mat_lona_back", "Lona Backlight Traslúcida", MaterialCategory.LONA) to Triple(26500.0, 1.0, 320L),
                    Triple("mat_lona_mesh", "Lona Mesh Microperforada", MaterialCategory.LONA) to Triple(23400.0, 1.0, 320L),
                    Triple("mat_bandera_poli", "Bandera Tela Poliéster Sublimada", MaterialCategory.BANDERA) to Triple(21500.0, 0.5, 150L),
                    Triple("mat_bandera_fly", "Bandera Fly Banner Doble Faz", MaterialCategory.BANDERA) to Triple(28900.0, 0.5, 150L)
                )
                starterMaterials.forEach { (idNameCat, specs) ->
                    val (docId, name, cat) = idNameCat
                    val (price, minSqm, rollCm) = specs
                    val ref = materialsCol.document(docId)
                    batch.set(
                        ref,
                        mapOf(
                            "userId" to uid,
                            "name" to name,
                            "category" to cat.wireKey,
                            "pricePerSqmArs" to price,
                            "minBillableSqm" to minSqm,
                            "maxRollWidthCm" to rollCm,
                            "active" to true,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            if (existingExtras.isEmpty) {
                path = "users/$uid/extras"
                val starterExtras = listOf(
                    Triple("ext_ojales", "Ojales metálicos", ExtraPricingType.PER_UNIT) to 450.0,
                    Triple("ext_refuerzo", "Refuerzo y soldadura perimetral", ExtraPricingType.PER_SQM) to 3200.0,
                    Triple("ext_laminado", "Laminado protector UV", ExtraPricingType.PER_SQM) to 6800.0,
                    Triple("ext_troquel", "Corte / Troquelado de contorno", ExtraPricingType.PER_SQM) to 4500.0,
                    Triple("ext_diseno", "Diseño gráfico y preprensa", ExtraPricingType.FIXED) to 12000.0,
                    Triple("ext_jareta", "Bolsillo / Jareta para asta", ExtraPricingType.FIXED) to 4200.0
                )
                starterExtras.forEach { (idNameType, price) ->
                    val (docId, name, pricingType) = idNameType
                    val ref = extrasCol.document(docId)
                    batch.set(
                        ref,
                        mapOf(
                            "userId" to uid,
                            "name" to name,
                            "pricingType" to pricingType.wireKey,
                            "priceArs" to price,
                            "active" to true,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveMaterial(userId: String, material: MaterialRate): Result<Unit> {
        val isNew = material.id.isBlank()
        val docId = if (isNew) "mat_${UUID.randomUUID().toString().replace("-", "").take(12)}" else material.id
        val path = "users/$userId/materials/$docId"
        return try {
            val uid = requireUserId(userId)
            val cleanName = material.name.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 80) { "El nombre del material debe tener entre 1 y 80 caracteres." }
            require(material.pricePerSqmArs > 0 && material.pricePerSqmArs <= 10_000_000) { "El precio por m² debe ser mayor a 0." }
            require(material.minBillableSqm >= 0 && material.minBillableSqm <= 100) { "El mínimo facturable es inválido." }
            require(material.maxRollWidthCm in 10..1000) { "El ancho máximo de rollo debe estar entre 10 y 1000 cm." }

            val docRef = userRoot(uid).collection("materials").document(docId)
            val notesClean = material.notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300)

            if (isNew) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "name" to cleanName,
                    "category" to material.categoryEnum().wireKey,
                    "pricePerSqmArs" to material.pricePerSqmArs,
                    "minBillableSqm" to material.minBillableSqm,
                    "maxRollWidthCm" to material.maxRollWidthCm,
                    "active" to material.active,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (notesClean != null) payload["notes"] = notesClean
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "name" to cleanName,
                    "category" to material.categoryEnum().wireKey,
                    "pricePerSqmArs" to material.pricePerSqmArs,
                    "minBillableSqm" to material.minBillableSqm,
                    "maxRollWidthCm" to material.maxRollWidthCm,
                    "active" to material.active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (notesClean != null) updates["notes"] = notesClean
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMaterial(userId: String, materialId: String): Result<Unit> {
        val path = "users/$userId/materials/$materialId"
        return try {
            val uid = requireUserId(userId)
            require(materialId.isNotBlank())
            userRoot(uid).collection("materials").document(materialId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveExtra(userId: String, extra: QuoteExtra): Result<Unit> {
        val isNew = extra.id.isBlank()
        val docId = if (isNew) "ext_${UUID.randomUUID().toString().replace("-", "").take(12)}" else extra.id
        val path = "users/$userId/extras/$docId"
        return try {
            val uid = requireUserId(userId)
            val cleanName = extra.name.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 80) { "El nombre del adicional debe tener entre 1 y 80 caracteres." }
            require(extra.priceArs >= 0 && extra.priceArs <= 10_000_000) { "El precio debe ser mayor o igual a 0." }

            val docRef = userRoot(uid).collection("extras").document(docId)
            if (isNew) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "pricingType" to extra.pricingTypeEnum().wireKey,
                        "priceArs" to extra.priceArs,
                        "active" to extra.active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "pricingType" to extra.pricingTypeEnum().wireKey,
                        "priceArs" to extra.priceArs,
                        "active" to extra.active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExtra(userId: String, extraId: String): Result<Unit> {
        val path = "users/$userId/extras/$extraId"
        return try {
            val uid = requireUserId(userId)
            require(extraId.isNotBlank())
            userRoot(uid).collection("extras").document(extraId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveClient(userId: String, client: Client): Result<String> {
        val isNew = client.id.isBlank()
        val docId = if (isNew) "cli_${UUID.randomUUID().toString().replace("-", "").take(12)}" else client.id
        val path = "users/$userId/clients/$docId"
        return try {
            val uid = requireUserId(userId)
            val first = client.firstName.trim()
            val last = client.lastName.trim()
            val phone = client.phone.trim()
            val email = client.email.trim()
            require(first.isNotEmpty() && first.length <= 60) { "Ingresá el nombre del cliente." }
            require(last.isNotEmpty() && last.length <= 60) { "Ingresá el apellido del cliente." }
            require(phone.isNotEmpty() && phone.length <= 40) { "Ingresá el teléfono del cliente." }
            require(email.isNotEmpty() && email.contains("@") && email.length <= 120) { "Ingresá un correo electrónico válido." }

            val docRef = userRoot(uid).collection("clients").document(docId)
            val notesClean = client.notes?.trim()?.take(500)

            if (isNew) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "firstName" to first,
                    "lastName" to last,
                    "phone" to phone,
                    "email" to email,
                    "ordersCount" to 0L,
                    "totalSpentArs" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!notesClean.isNullOrEmpty()) payload["notes"] = notesClean
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "firstName" to first,
                    "lastName" to last,
                    "phone" to phone,
                    "email" to email,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (notesClean != null) updates["notes"] = notesClean
                docRef.update(updates).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createOrderFromQuote(
        userId: String,
        client: Client,
        lines: List<QuoteDraftLine>,
        discountArs: Double,
        priority: OrderPriority,
        dueDateLabel: String?,
        notes: String?,
        orderNumberHint: String
    ): Result<PrintOrder> {
        val orderId = "ord_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "users/$userId/orders/$orderId"
        return try {
            val uid = requireUserId(userId)
            require(client.id.isNotBlank()) { "Seleccioná o registrá un cliente antes de crear el pedido." }
            require(client.email.isNotBlank()) { "El cliente necesita un correo electrónico para las notificaciones." }
            require(lines.isNotEmpty()) { "Agregá al menos un ítem al presupuesto." }

            val orderItems = lines.map { it.toOrderLineItem() }
            val totalSqm = orderItems.sumOf { it.areaSqm }.coerceAtLeast(0.01)
            val subtotalArs = orderItems.sumOf { it.lineTotalArs }
            val safeDiscount = discountArs.coerceIn(0.0, subtotalArs)
            val totalArs = (subtotalArs - safeDiscount).coerceAtLeast(0.0)

            val distinctCategories = orderItems.map { it.category }.distinct()
            val primaryCategory = if (distinctCategories.size == 1) distinctCategories.first() else "mixto"

            val summary = orderItems.joinToString(" + ") {
                "${it.quantity}× ${it.materialName} (${Formatters.formatDimensions(it.widthCm, it.heightCm)})"
            }.take(400)

            val yearMonth = Formatters.currentYearMonth()
            val dueClean = dueDateLabel?.trim()?.takeIf { it.isNotEmpty() }?.take(40)
            val notesClean = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(600)

            val orderRef = userRoot(uid).collection("orders").document(orderId)
            val clientRef = userRoot(uid).collection("clients").document(client.id)

            val orderPayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "orderNumber" to orderNumberHint.take(30),
                "clientId" to client.id,
                "clientName" to client.fullName.take(120),
                "clientEmail" to client.email.trim().take(120),
                "clientPhone" to client.phone.trim().take(40),
                "status" to OrderStatus.PENDIENTE.wireKey,
                "priority" to priority.wireKey,
                "primaryCategory" to primaryCategory,
                "itemsSummary" to summary,
                "items" to orderItems.map { it.toFirestoreMap() },
                "totalSqm" to totalSqm,
                "subtotalArs" to subtotalArs,
                "discountArs" to safeDiscount,
                "totalArs" to totalArs,
                "yearMonth" to yearMonth,
                "emailNotificationCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (dueClean != null) orderPayload["dueDateLabel"] = dueClean
            if (notesClean != null) orderPayload["notes"] = notesClean

            val batch = db.batch()
            batch.set(orderRef, orderPayload)
            batch.update(
                clientRef,
                mapOf(
                    "ordersCount" to FieldValue.increment(1L),
                    "totalSpentArs" to FieldValue.increment(totalArs),
                    "lastOrderAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            val createdOrder = PrintOrder(
                id = orderId,
                userId = uid,
                orderNumber = orderNumberHint,
                clientId = client.id,
                clientName = client.fullName,
                clientEmail = client.email,
                clientPhone = client.phone,
                status = OrderStatus.PENDIENTE.wireKey,
                priority = priority.wireKey,
                primaryCategory = primaryCategory,
                itemsSummary = summary,
                items = orderItems,
                totalSqm = totalSqm,
                subtotalArs = subtotalArs,
                discountArs = safeDiscount,
                totalArs = totalArs,
                yearMonth = yearMonth,
                dueDateLabel = dueClean,
                notes = notesClean,
                emailNotificationCount = 0L
            )
            Result.success(createdOrder)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(
        userId: String,
        order: PrintOrder,
        newStatus: OrderStatus,
        recordEmailDraft: Boolean
    ): Result<Unit> {
        val path = "users/$userId/orders/${order.id}"
        return try {
            val uid = requireUserId(userId)
            require(order.id.isNotBlank())
            require(!order.statusEnum().isTerminal) {
                "Este pedido ya está en estado final (${order.statusEnum().label})."
            }

            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.wireKey,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (recordEmailDraft) {
                updates["lastEmailNotifiedStatus"] = newStatus.wireKey
                updates["emailNotificationCount"] = order.emailNotificationCount + 1L
            } else {
                updates["lastEmailNotifiedStatus"] = order.lastEmailNotifiedStatus ?: ""
                updates["emailNotificationCount"] = order.emailNotificationCount
            }

            userRoot(uid).collection("orders").document(order.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun logEmailDraftResent(userId: String, order: PrintOrder): Result<Unit> {
        val path = "users/$userId/orders/${order.id}"
        return try {
            val uid = requireUserId(userId)
            userRoot(uid).collection("orders").document(order.id).update(
                mapOf(
                    "lastEmailNotifiedStatus" to order.status,
                    "emailNotificationCount" to order.emailNotificationCount + 1L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderMetadata(
        userId: String,
        orderId: String,
        priority: OrderPriority,
        dueDateLabel: String?,
        notes: String?
    ): Result<Unit> {
        val path = "users/$userId/orders/$orderId"
        return try {
            val uid = requireUserId(userId)
            val updates = mutableMapOf<String, Any>(
                "priority" to priority.wireKey,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            dueDateLabel?.trim()?.take(40)?.let { updates["dueDateLabel"] = it }
            notes?.trim()?.take(600)?.let { updates["notes"] = it }
            userRoot(uid).collection("orders").document(orderId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOrder(userId: String, orderId: String): Result<Unit> {
        val path = "users/$userId/orders/$orderId"
        return try {
            val uid = requireUserId(userId)
            userRoot(uid).collection("orders").document(orderId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
