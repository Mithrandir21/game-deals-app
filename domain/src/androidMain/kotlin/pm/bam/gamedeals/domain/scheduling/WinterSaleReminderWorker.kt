package pm.bam.gamedeals.domain.scheduling

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleReminder
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleReminderDecision
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleReminderPresenter

/** Fires the sale reminder only if the event is still on and alerts are still enabled when it comes due. */
internal class WinterSaleReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params), KoinComponent {

    override suspend fun doWork(): Result = when (get<WinterSaleReminder>().claimDelivery()) {
        WinterSaleReminderDecision.Show -> {
            get<WinterSaleReminderPresenter>().present()
            // Only once it is posted: a worker stopped before this runs again and posts it again, rather than never.
            get<WinterSaleReminder>().markDelivered()
            Result.success()
        }
        WinterSaleReminderDecision.Retry -> if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
        WinterSaleReminderDecision.Skip -> Result.success()
    }

    private companion object {
        /** With the scheduler's growing wait this covers about two hours of document-host outage. */
        const val MAX_RETRIES = 6
    }
}
