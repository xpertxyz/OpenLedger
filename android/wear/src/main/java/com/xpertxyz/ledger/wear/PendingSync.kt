package com.xpertxyz.ledger.wear

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters

/**
 * Posts the expenses that were logged with no route to the server.
 *
 * A watch spends a good part of its day out of range of the phone it proxies through, and an
 * app that refuses to record a spend until it can reach a server is an app nobody trusts at a
 * till. So an add that cannot go out is kept, and this drains the queue the next time Android
 * says there is a network.
 */
class PendingSync(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        // Only the online ledger needs a token; the phone is reached over the Data Layer.
        if (Store.mode(ctx) == Store.ONLINE && Store.token(ctx) == null) {
            // Unpaired while things were queued. Nothing bound for the website can ever be
            // delivered now, and holding it would resurrect old spends against whatever
            // account is paired next. Entries for the phone are untouched.
            Store.editPending(ctx) { q -> q.filter { Store.modeOf(it) != Store.ONLINE } }
            return Result.success()
        }

        // Oldest first: the queue is a ledger of what happened, and it should land in the
        // order it happened.
        val here = Store.mode(ctx)
        // Entries that are finished with — delivered, or refused for good. They are removed by
        // key from the queue as it stands at the END, never by writing back this snapshot: the
        // add screen may queue another expense while these are in flight.
        val settled = HashSet<String>()
        for (item in Store.pending(ctx)) {
            // Bound for the other ledger. Held, not posted and not dropped: it will go out the
            // next time that ledger is the one selected. Posting it now would file a spend
            // into a household that never made it.
            if (Store.modeOf(item) != here) continue
            val r = Api.addExpense(
                ctx,
                item.optString("amount"),
                item.optInt("category_id"),
                item.optString("note"),
                // The day it was spent, not the day the queue drained. Older entries have none
                // and are filed today, which is all they ever got.
                date = item.optString("date").ifEmpty { null },
                // Always a retry by definition. This is what stops a spend whose reply was
                // lost from being filed twice — see the dedupe in api.php.
                retry = true,
            )
            when (r) {
                is Api.Result.Ok -> { Store.saveSummary(ctx, r.body); settled += Store.keyOf(item) }
                // The ledger said no — an amount over the cap, a day already full. Retrying
                // would never change the answer, so the entry is dropped rather than left to
                // block everything queued behind it. Only api.php's own refusals land here; a
                // host error is Offline (see Api.call) and keeps the entry.
                is Api.Result.Rejected -> settled += Store.keyOf(item)
                Api.Result.Unpaired -> {
                    Store.forget(ctx)
                    Store.editPending(ctx) { q -> q.filter { Store.modeOf(it) != Store.ONLINE } }
                    LedgerTileService.refresh(ctx); LedgerComplication.refresh(ctx)
                    return Result.success()
                }
                // Both mean "not now, keep it", and there is no point trying the rest. The
                // phone app may be installed later.
                Api.Result.NoPhone, Api.Result.Offline -> break
            }
        }
        Store.editPending(ctx) { q -> q.filter { Store.keyOf(it) !in settled } }
        LedgerTileService.refresh(ctx); LedgerComplication.refresh(ctx)
        // Retry only for this ledger's entries. Ones parked for the other ledger go out when it
        // is selected again (MainActivity schedules this on resume); backing off for them here
        // would keep a job alive for hours with nothing it is allowed to send.
        return if (Store.pendingHere(ctx).isEmpty()) Result.success() else Result.retry()
    }

    companion object {
        private const val NAME = "pending-expenses"

        fun schedule(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniqueWork(
                NAME,
                // KEEP, not REPLACE: three adds in a row out of range should not each reset
                // the backoff of the job that is already waiting for a network.
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<PendingSync>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build(),
            )
        }
    }
}
