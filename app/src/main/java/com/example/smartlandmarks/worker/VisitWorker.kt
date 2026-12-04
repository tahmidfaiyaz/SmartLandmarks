package com.example.smartlandmarks.worker

import android.content.Context
import androidx.work.*
import com.example.smartlandmarks.LandmarkApp
import com.example.smartlandmarks.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit

// One persistent unique work request per local visit, online or offline.
class VisitWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as LandmarkApp).repository
        val dao = repo.db.visits()
        val id = inputData.getLong("visit_id", -1)
        var row = dao.get(id) ?: return Result.success()
        if (row.status == "failed") return Result.success()
        try {
            if (row.status == "done") { repo.refresh(); return Result.success() }
            val key = repo.requiredKey()
            if (row.jobId == null) {
                val reply = repo.api.visit(key, VisitRequest(row.landmarkId, row.userLat, row.userLon))
                check(reply.jobId > 0) { "No valid job ID returned." }
                row = row.copy(jobId = reply.jobId, status = "pending", error = null)
                dao.update(row) // Save before polling; do not POST again once jobId is stored.
            }
            repeat(8) {
                val reply = repo.api.job(key, requireNotNull(row.jobId))
                when (reply.status) {
                    "done" -> {
                        val distance = reply.distance ?: error("Completed job has no distance.")
                        row = row.copy(status = "done", distance = distance, error = null)
                        dao.update(row)
                        repo.refresh() // Refresh server-computed scores, not a local formula.
                        return Result.success()
                    }
                    "failed" -> { dao.update(row.copy(status = "failed", error = reply.error ?: "Server rejected visit")); return Result.success() }
                    "pending" -> delay(2000)
                    else -> error("Unknown job status: ${reply.status}")
                }
            }
            return Result.retry() // Bounded polling window; WorkManager backs off and resumes.
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            val transient = e is IOException || (e is HttpException && (e.code() >= 500 || e.code() in listOf(408, 429)))
            if (transient) return Result.retry()
            if (row.status != "done") dao.update(row.copy(status = "failed", error = errorMessage(e)))
            return Result.failure()
        }
    }
    companion object {
        fun schedule(context: Context, id: Long) {
            val work = OneTimeWorkRequestBuilder<VisitWorker>()
                .setInputData(workDataOf("visit_id" to id))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context).enqueueUniqueWork("visit-$id", ExistingWorkPolicy.KEEP, work)
        }
    }
}
