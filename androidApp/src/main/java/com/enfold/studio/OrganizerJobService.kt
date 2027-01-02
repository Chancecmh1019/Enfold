package com.enfold.studio

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Device-local work remains queued when the UI exits. No foreground service or network is required. */
class OrganizerJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var invocation: JobParameters? = null
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work?.cancel()
        invocation = params
        work = scope.launch {
            var retry = true
            var organizer: AutomaticOrganizer? = null
            try {
                val current = withContext(Dispatchers.IO) { sharedAutomaticOrganizer(application) }
                organizer = current
                retry = withContext(Dispatchers.IO) { current.runScheduledPass() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A process or I/O interruption leaves the on-disk ticket intact.
            } finally {
                if (invocation === params) {
                    invocation = null
                    jobFinished(params, retry)
                    if (!retry) organizer?.reconsiderScheduledWork()
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        if (invocation?.jobId == params.jobId) {
            invocation = null
            work?.cancel()
            work = null
        }
        return true
    }

    override fun onDestroy() {
        invocation = null
        scope.cancel()
        super.onDestroy()
    }

    internal companion object {
        const val ID = 0x454E46

        private fun scheduler(context: Context): JobScheduler =
            checkNotNull(context.getSystemService(JobScheduler::class.java))

        fun isScheduled(context: Context): Boolean = scheduler(context).getPendingJob(ID) != null

        @Synchronized fun schedule(context: Context): Boolean {
            val service = scheduler(context)
            if (service.getPendingJob(ID) != null) return true
            val job = JobInfo.Builder(ID, ComponentName(context, OrganizerJobService::class.java))
                .setPersisted(true)
                .setOverrideDeadline(0)
                .setBackoffCriteria(15_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build()
            return service.schedule(job) == JobScheduler.RESULT_SUCCESS
        }
    }
}
