package com.enfold.studio

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.util.Log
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
            var result = OrganizerPassResult.RETRY
            var organizer: AutomaticOrganizer? = null
            try {
                val current = withContext(Dispatchers.IO) { sharedAutomaticOrganizer(application) }
                organizer = current
                result = withContext(Dispatchers.IO) { current.runScheduledPass() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A process or I/O interruption leaves the on-disk ticket intact.
            } finally {
                if (invocation === params) {
                    invocation = null
                    // Persist the successor while this job still owns the process.
                    // If Android rejects it, retry the current persistent job instead.
                    val retry = when (result) {
                        OrganizerPassResult.RETRY -> true
                        OrganizerPassResult.CONTINUE ->
                            !runCatching { scheduleSuccessor(application, params.jobId) }.getOrDefault(false)
                        OrganizerPassResult.DONE -> false
                    }
                    jobFinished(params, retry)
                    if (!retry && result == OrganizerPassResult.DONE) organizer?.reconsiderScheduledWork()
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        if (BuildConfig.DEBUG && Build.VERSION.SDK_INT >= 31) {
            Log.d("EnfoldPerf", "organizer_job_stop reason=" + params.stopReason)
        }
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
        private const val SUCCESSOR_ID = ID + 1

        private fun scheduler(context: Context): JobScheduler =
            checkNotNull(context.getSystemService(JobScheduler::class.java))

        fun isScheduled(context: Context): Boolean = scheduler(context).let { jobs ->
            jobs.getPendingJob(ID) != null || jobs.getPendingJob(SUCCESSOR_ID) != null
        }

        @Synchronized fun schedule(context: Context): Boolean =
            isScheduled(context) || enqueue(context, ID)

        @Synchronized private fun scheduleSuccessor(context: Context, currentId: Int): Boolean {
            val target = if (currentId == ID) SUCCESSOR_ID else ID
            return scheduler(context).getPendingJob(target) != null || enqueue(context, target)
        }

        private fun enqueue(context: Context, id: Int): Boolean {
            val jobs = scheduler(context)
            val job = JobInfo.Builder(id, ComponentName(context, OrganizerJobService::class.java))
                .setPersisted(true)
                .setOverrideDeadline(0)
                .setBackoffCriteria(15_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build()
            return jobs.schedule(job) == JobScheduler.RESULT_SUCCESS
        }
    }
}
