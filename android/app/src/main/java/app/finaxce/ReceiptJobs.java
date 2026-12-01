package app.finaxce;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.util.Log;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class ReceiptJobs extends JobService {
    private static final int PERIODIC = 71801;
    private static final int CHANGES = 71802;
    private static final int CONTINUE = 71803;
    private final Map<Integer, JobParameters> running = new HashMap<>();

    static void configure(Context context, boolean reset) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (reset) {
            scheduler.cancel(PERIODIC);
            scheduler.cancel(CHANGES);
            scheduler.cancel(CONTINUE);
        }
        ReceiptWatch.Config config = ReceiptWatch.config(context);
        if (!config.enabled || !ReceiptWatch.isPkr(context)) return;
        ComponentName service = new ComponentName(context, ReceiptJobs.class);
        if (scheduler.getPendingJob(PERIODIC) == null) {
            schedule(scheduler, new JobInfo.Builder(PERIODIC, service)
                    .setPersisted(true).setPeriodic(TimeUnit.MINUTES.toMillis(15)).build());
        }
        if (scheduler.getPendingJob(CHANGES) == null) watchChanges(scheduler, service, config);
    }

    private static void watchChanges(JobScheduler scheduler, ComponentName service, ReceiptWatch.Config config) {
        schedule(scheduler, new JobInfo.Builder(CHANGES, service)
                .addTriggerContentUri(new JobInfo.TriggerContentUri(ReceiptWatch.childUri(config.folder),
                        JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
                .setTriggerContentUpdateDelay(2200)
                .setTriggerContentMaxDelay(10000)
                .build());
    }

    private static void schedule(JobScheduler scheduler, JobInfo job) {
        if (scheduler.schedule(job) == JobScheduler.RESULT_FAILURE) {
            Log.w("Finaxce", "Could not schedule a receipt scan");
        }
    }

    @Override public boolean onStartJob(JobParameters parameters) {
        int id = parameters.getJobId();
        running.put(id, parameters);
        ReceiptWatch.scanAsync(this, report -> {
            if (running.get(id) != parameters) return;
            running.remove(id);
            jobFinished(parameters, false);
            ReceiptWatch.Config config = ReceiptWatch.config(this);
            if (!config.enabled || !ReceiptWatch.isPkr(this)) return;
            JobScheduler scheduler = getSystemService(JobScheduler.class);
            ComponentName service = new ComponentName(this, ReceiptJobs.class);
            if (id == CHANGES || scheduler.getPendingJob(CHANGES) == null) {
                watchChanges(scheduler, service, config);
            }
            if (report.more && scheduler.getPendingJob(CONTINUE) == null) {
                schedule(scheduler, new JobInfo.Builder(CONTINUE, service).setMinimumLatency(3500).build());
            }
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters parameters) {
        running.remove(parameters.getJobId());
        return ReceiptWatch.config(this).enabled;
    }
}
