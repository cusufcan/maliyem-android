package com.mercan.maliyem

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.util.Log
import com.mercan.maliyem.data.local.AccountDao
import com.mercan.maliyem.data.local.BudgetDao
import com.mercan.maliyem.data.local.BudgetEntity
import com.mercan.maliyem.data.local.GoalEntryEntity
import com.mercan.maliyem.data.local.SavingsGoalDao
import com.mercan.maliyem.data.local.SavingsGoalEntity
import com.mercan.maliyem.data.local.CategoryDao
import com.mercan.maliyem.data.local.DefaultAccounts
import com.mercan.maliyem.data.local.TransactionDao
import com.mercan.maliyem.data.local.TransactionEntity
import com.mercan.maliyem.data.local.TransactionType
import dagger.hilt.android.AndroidEntryPoint
import java.time.Clock
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Panodaki Kasım örneğini içinde bulunulan aya (ya da `--ei monthOffset -3` ile 3 ay öncesine) ekler.
 * `--ei expensePercent 85` giderleri yüzde olarak ölçekler (grafikte aylar farklı görünsün diye).
 * `--ez plans true` bütçe ve birikim hedefi de ekler.
 * `--es lang en` notları İngilizce yazar (mağaza görselleri için).
 * Yalnız debug derlemesinde var.
 */
@AndroidEntryPoint
class DebugSeedReceiver : BroadcastReceiver() {
    @Inject lateinit var accounts: AccountDao
    @Inject lateinit var categories: CategoryDao
    @Inject lateinit var transactions: TransactionDao
    @Inject lateinit var clock: Clock
    @Inject lateinit var budgets: BudgetDao
    @Inject lateinit var goals: SavingsGoalDao

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val accountId = accounts.getAll().first { it.key == DefaultAccounts.CASH }.id
                val byKey = categories.observeAll().first().associateBy { it.key }
                val month = YearMonth.now(clock).plusMonths(intent.getIntExtra("monthOffset", 0).toLong())
                val now = clock.millis()
                val english = intent.getStringExtra("lang") == "en"
                val expensePercent = intent.getIntExtra("expensePercent", 100)
                val rows = SAMPLE.mapIndexedNotNull { index, (day, key, noteTr, noteEn, amount) ->
                    val note = if (english) noteEn else noteTr
                    val category = byKey[key] ?: return@mapIndexedNotNull null
                    TransactionEntity(
                        type = category.type,
                        amountMinor = if (category.type == TransactionType.EXPENSE) amount * expensePercent / 100 else amount,
                        categoryId = category.id,
                        date = month.atDay(day.coerceAtMost(month.lengthOfMonth())),
                        note = note,
                        createdAt = now + index,
                        accountId = accountId,
                    )
                }
                transactions.insertAll(rows)
                if (intent.getBooleanExtra("plans", false)) {
                    budgets.insertAll(
                        listOf("groceries" to 500_000L, "dining" to 200_000L, "bills" to 250_000L).mapNotNull { (key, limit) ->
                            byKey[key]?.let { BudgetEntity(categoryId = it.id, limitMinor = limit, createdAt = now) }
                        },
                    )
                    val today = month.atDay(1)
                    val laptop = goals.insert(SavingsGoalEntity(name = if (english) "New laptop" else "Yeni bilgisayar", targetMinor = 4_500_000, deadline = today.plusMonths(5), icon = "laptop", createdAt = now))
                    val trip = goals.insert(SavingsGoalEntity(name = if (english) "Summer trip" else "Yaz tatili", targetMinor = 3_000_000, deadline = today.plusMonths(7), icon = "plane", createdAt = now + 1))
                    goals.insertEntries(
                        listOf(
                            GoalEntryEntity(goalId = laptop, amountMinor = 1_500_000, date = today.minusMonths(2), note = null),
                            GoalEntryEntity(goalId = laptop, amountMinor = 1_200_000, date = today, note = null),
                            GoalEntryEntity(goalId = trip, amountMinor = 900_000, date = today, note = null),
                        ),
                    )
                }
                Log.i("DebugSeed", "${rows.size} kayıt eklendi: $month")
            } catch (error: SQLiteException) {
                Log.e("DebugSeed", "Örnek kayıtlar eklenemedi", error)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val SAMPLE = listOf(
            Seed(1, "salary", "Kasım maaşı", "Salary", 2_850_000),
            Seed(1, "rent", "Ev kirası", "Rent", 1_100_000),
            Seed(3, "groceries", "Haftalık alışveriş", "Weekly groceries", 116_420),
            Seed(5, "bills", "İnternet", "Internet", 39_900),
            Seed(8, "transport", "İzmirim kart", "Transit card", 50_000),
            Seed(10, "groceries", "Pazar", "Farmers market", 109_890),
            Seed(12, "dining", "Akşam yemeği", "Dinner out", 64_000),
            Seed(14, "health", "Eczane", "Pharmacy", 45_000),
            Seed(16, "bills", "Su", "Water", 30_200),
            Seed(17, "groceries", "Haftalık alışveriş", "Weekly groceries", 102_465),
            Seed(19, "other_expense", "Kitap", "Book", 38_000),
            Seed(20, "bills", "Doğalgaz", "Gas", 79_900),
            Seed(21, "dining", "Doğum günü yemeği", "Birthday dinner", 114_550),
            Seed(22, "transport", "İzmirim kart", "Transit card", 50_000),
            Seed(23, "groceries", "Haftalık alışveriş", "Weekly groceries", 68_480),
            Seed(24, "bills", "Elektrik", "Electricity", 64_075),
            Seed(25, "freelance", "Logo tasarımı", "Logo design", 320_000),
            Seed(25, "dining", "Kahve", "Coffee", 8_500),
            Seed(26, "transport", "İzmirim kart", "Transit card", 25_000),
            Seed(26, "other_expense", "Berber", "Barber", 60_000),
            Seed(26, "groceries", "Migros", "Supermarket", 41_285),
        )
    }

    private data class Seed(val day: Int, val key: String, val note: String, val noteEn: String, val amountMinor: Long)
}
