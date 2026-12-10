package app.tally.data.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import app.tally.data.repo.LedgerRepository
import app.tally.domain.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Plain CSV files in the app's cache, handed to the share sheet through the FileProvider.
 * Previous exports are deleted first so the cache never grows.
 */
class CsvExporter(private val context: Context, private val repo: LedgerRepository) {

    suspend fun exportTransactions(): Uri = withContext(Dispatchers.IO) {
        val rows = repo.allTransactionsWithCategory()
        write("tally-transactions-${LocalDate.now()}.csv") { out ->
            out.appendLine("date,type,amount,title,category,note,source")
            rows.forEach { row ->
                val tx = row.tx
                out.appendLine(
                    listOf(
                        LocalDate.ofEpochDay(tx.epochDay).toString(),
                        tx.type.name.lowercase(),
                        dollars(tx.amountCents),
                        tx.title,
                        row.category?.name.orEmpty(),
                        tx.note.orEmpty(),
                        tx.source.name.lowercase(),
                    ).joinToString(",") { csv(it) },
                )
            }
        }
    }

    suspend fun exportSubscriptions(): Uri = withContext(Dispatchers.IO) {
        val subs = repo.allSubscriptions()
        val categories = repo.getCategories().associate { it.id to it.name }
        write("tally-subscriptions-${LocalDate.now()}.csv") { out ->
            out.appendLine("name,amount,cycle,next_due,category,remind_days_before,cancel_by,auto_post,note")
            subs.forEach { s ->
                out.appendLine(
                    listOf(
                        s.name,
                        dollars(s.amountCents),
                        s.cycle.name.lowercase(),
                        LocalDate.ofEpochDay(s.nextDueEpochDay).toString(),
                        categories[s.categoryId].orEmpty(),
                        s.remindDaysBefore.toString(),
                        s.cancelByEpochDay?.let { LocalDate.ofEpochDay(it).toString() }.orEmpty(),
                        s.autoPost.toString(),
                        s.note.orEmpty(),
                    ).joinToString(",") { csv(it) },
                )
            }
        }
    }

    private fun write(name: String, body: (StringBuilder) -> Unit): Uri {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, name)
        val text = StringBuilder().also(body).toString()
        file.writeText(text, Charsets.UTF_8)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun dollars(cents: Long) = BigDecimal.valueOf(cents).movePointLeft(2).toPlainString()

    private fun csv(value: String) = "\"" + value.replace("\"", "\"\"") + "\""
}
