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

class FinanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")

    private fun periodsCollection(userId: String) =
        db.collection("users").document(userId).collection("periods")

    fun observePeriods(userId: String): Flow<List<BudgetPeriod>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/periods"
        emitAll(
            periodsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BudgetPeriod::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<BudgetPeriod> { it.active }
                            .thenByDescending { it.startDateEpochDay }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeExpenses(userId: String, periodId: String): Flow<List<ExpenseEntry>> = flow {
        require(userId.isNotBlank() && periodId.isNotBlank()) { "User ID and Period ID must not be blank" }
        val path = "users/$userId/periods/$periodId/expenses"
        emitAll(
            periodsCollection(userId).document(periodId).collection("expenses")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ExpenseEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<ExpenseEntry> { it.dateEpochDay }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeIncomes(userId: String, periodId: String): Flow<List<IncomeTopUp>> = flow {
        require(userId.isNotBlank() && periodId.isNotBlank()) { "User ID and Period ID must not be blank" }
        val path = "users/$userId/periods/$periodId/incomes"
        emitAll(
            periodsCollection(userId).document(periodId).collection("incomes")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        IncomeTopUp::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<IncomeTopUp> { it.dateEpochDay }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createPeriod(
        title: String,
        initialBudget: Long,
        reservePercent: Int,
        mealsPerDay: Int,
        startDateEpochDay: Long,
        endDateEpochDay: Long,
        existingActivePeriodIds: List<String>
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/periods"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Nama periode tidak boleh kosong." }
            require(initialBudget in 1L..1_000_000_000_000L) { "Nominal uang masuk harus lebih dari 0." }
            require(reservePercent in 0..50) { "Dana cadangan harus antara 0% sampai 50%." }
            require(mealsPerDay in 1..6) { "Frekuensi makan harus antara 1 sampai 6 kali." }
            require(endDateEpochDay >= startDateEpochDay) { "Tanggal akhir harus setelah atau sama dengan tanggal mulai." }

            val colRef = periodsCollection(uid)
            val newDocRef = colRef.document()
            docPath = newDocRef.path

            val batch = db.batch()
            for (oldId in existingActivePeriodIds) {
                if (oldId.isNotBlank()) {
                    batch.update(
                        colRef.document(oldId),
                        mapOf(
                            "active" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "initialBudget" to initialBudget,
                "additionalIncome" to 0L,
                "reservePercent" to reservePercent,
                "mealsPerDay" to mealsPerDay,
                "startDateEpochDay" to startDateEpochDay,
                "endDateEpochDay" to endDateEpochDay,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(newDocRef, payload)
            batch.commit().await()
            Result.success(newDocRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePeriod(
        periodId: String,
        title: String,
        initialBudget: Long,
        reservePercent: Int,
        mealsPerDay: Int,
        startDateEpochDay: Long,
        endDateEpochDay: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/periods/$periodId"
        return try {
            val uid = requireUserId()
            require(periodId.isNotBlank()) { "Period ID tidak valid." }
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Nama periode tidak boleh kosong." }
            require(initialBudget in 1L..1_000_000_000_000L) { "Nominal uang masuk harus lebih dari 0." }
            require(reservePercent in 0..50) { "Dana cadangan harus antara 0% sampai 50%." }
            require(mealsPerDay in 1..6) { "Frekuensi makan harus antara 1 sampai 6 kali." }
            require(endDateEpochDay >= startDateEpochDay) { "Tanggal akhir harus setelah atau sama dengan tanggal mulai." }

            val docRef = periodsCollection(uid).document(periodId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "initialBudget" to initialBudget,
                    "reservePercent" to reservePercent,
                    "mealsPerDay" to mealsPerDay,
                    "startDateEpochDay" to startDateEpochDay,
                    "endDateEpochDay" to endDateEpochDay,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setActivePeriod(targetPeriodId: String, allPeriodIds: List<String>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/periods/$targetPeriodId"
        return try {
            val uid = requireUserId()
            require(targetPeriodId.isNotBlank()) { "Period ID tidak valid." }
            val colRef = periodsCollection(uid)
            docPath = colRef.document(targetPeriodId).path

            val batch = db.batch()
            for (pid in allPeriodIds) {
                if (pid.isNotBlank()) {
                    batch.update(
                        colRef.document(pid),
                        mapOf(
                            "active" to (pid == targetPeriodId),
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
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addExpense(
        periodId: String,
        amount: Long,
        note: String,
        category: ExpenseCategory,
        dateEpochDay: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/periods/$periodId/expenses"
        return try {
            val uid = requireUserId()
            require(periodId.isNotBlank()) { "Pilih periode anggaran terlebih dahulu." }
            require(amount in 1L..1_000_000_000_000L) { "Nominal pengeluaran harus lebih dari 0." }
            val cleanNote = note.trim().take(150)

            val docRef = periodsCollection(uid)
                .document(periodId)
                .collection("expenses")
                .document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "periodId" to periodId,
                "amount" to amount,
                "note" to cleanNote,
                "category" to category.name,
                "dateEpochDay" to dateEpochDay,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateExpense(
        periodId: String,
        expenseId: String,
        amount: Long,
        note: String,
        category: ExpenseCategory,
        dateEpochDay: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/periods/$periodId/expenses/$expenseId"
        return try {
            val uid = requireUserId()
            require(periodId.isNotBlank() && expenseId.isNotBlank()) { "ID pengeluaran tidak valid." }
            require(amount in 1L..1_000_000_000_000L) { "Nominal pengeluaran harus lebih dari 0." }
            val cleanNote = note.trim().take(150)

            val docRef = periodsCollection(uid)
                .document(periodId)
                .collection("expenses")
                .document(expenseId)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "amount" to amount,
                    "note" to cleanNote,
                    "category" to category.name,
                    "dateEpochDay" to dateEpochDay,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(periodId: String, expenseId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/periods/$periodId/expenses/$expenseId"
        return try {
            val uid = requireUserId()
            require(periodId.isNotBlank() && expenseId.isNotBlank()) { "ID pengeluaran tidak valid." }
            val docRef = periodsCollection(uid)
                .document(periodId)
                .collection("expenses")
                .document(expenseId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addIncomeTopUp(
        periodId: String,
        amount: Long,
        note: String,
        dateEpochDay: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/periods/$periodId/incomes"
        return try {
            val uid = requireUserId()
            require(periodId.isNotBlank()) { "Periode tidak valid." }
            require(amount in 1L..1_000_000_000_000L) { "Nominal pemasukan harus lebih dari 0." }
            val cleanNote = note.trim().take(150)

            val periodRef = periodsCollection(uid).document(periodId)
            val incomeRef = periodRef.collection("incomes").document()
            docPath = incomeRef.path

            val batch = db.batch()
            batch.set(
                incomeRef,
                mapOf(
                    "userId" to uid,
                    "periodId" to periodId,
                    "amount" to amount,
                    "note" to cleanNote,
                    "dateEpochDay" to dateEpochDay,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                periodRef,
                mapOf(
                    "additionalIncome" to FieldValue.increment(amount),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteIncomeTopUp(
        periodId: String,
        incomeId: String,
        amount: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/periods/$periodId/incomes/$incomeId"
        return try {
            val uid = requireUserId()
            require(periodId.isNotBlank() && incomeId.isNotBlank()) { "ID pemasukan tidak valid." }
            val periodRef = periodsCollection(uid).document(periodId)
            val incomeRef = periodRef.collection("incomes").document(incomeId)
            docPath = incomeRef.path

            db.runTransaction { tx ->
                val periodSnap = tx.get(periodRef)
                val currentAdditional = periodSnap.getLong("additionalIncome") ?: 0L
                val updatedAdditional = (currentAdditional - amount).coerceAtLeast(0L)
                tx.delete(incomeRef)
                tx.update(
                    periodRef,
                    mapOf(
                        "additionalIncome" to updatedAdditional,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
