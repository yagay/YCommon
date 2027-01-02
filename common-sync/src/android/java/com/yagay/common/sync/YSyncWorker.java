package com.yagay.common.sync;

import android.content.Context;
import androidx.work.Constraints;
import androidx.work.Operation;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.yagay.common.androidx.YWorkScheduler;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

/** WorkManager bridge for YSyncQueue. Register a queue handler before scheduling; the handler is
 * called on WorkManager's worker thread, never on the main thread. Durable work returns retry while
 * due or backed-off operations remain, and succeeds when the queue has no PENDING entries. */
public final class YSyncWorker extends Worker {
    private static final ConcurrentHashMap<String, YSyncQueue.Handler> HANDLERS = new ConcurrentHashMap<>();
    private static final String NAMESPACE = "sync";

    public YSyncWorker(Context context, WorkerParameters parameters) {
        super(context, parameters);
    }

    public static void register(String queueId, YSyncQueue.Handler handler) {
        validateQueueId(queueId);
        if (handler == null) throw new IllegalArgumentException("handler");
        HANDLERS.put(queueId, handler);
    }

    public static void unregister(String queueId) {
        if (queueId != null) HANDLERS.remove(queueId);
    }

    public static File journal(Context context, String queueId) {
        validateQueueId(queueId);
        Context app = context.getApplicationContext();
        return new File(new File(app.getFilesDir(), "ycommon-sync"), queueId + ".json");
    }

    public static Operation schedule(Context context, String queueId, YSyncQueue.Handler handler,
                                                    Constraints constraints, long delayMillis) {
        register(queueId, handler);
        WorkManager manager = WorkManager.getInstance(context.getApplicationContext());
        YWorkScheduler scheduler = new YWorkScheduler(manager, NAMESPACE);
        return scheduler.enqueue(queueId, "sync", YSyncWorker.class,
            constraints == null ? Constraints.NONE : constraints, Math.max(0, delayMillis));
    }

    public static void cancel(Context context, String queueId) {
        validateQueueId(queueId);
        WorkManager.getInstance(context.getApplicationContext())
            .cancelUniqueWork("ycommon:" + NAMESPACE + ":" + queueId);
    }

    private static void validateQueueId(String queueId) {
        if (queueId == null || !queueId.matches("[A-Za-z0-9_.-]{1,80}"))
            throw new IllegalArgumentException("queue id");
    }

    @Override public Result doWork() {
        String queueId = getInputData().getString(YWorkScheduler.KEY_ID);
        if (queueId == null) queueId = getInputData().getString("queue_id");
        if (queueId == null || !queueId.matches("[A-Za-z0-9_.-]{1,80}")) return Result.failure();
        YSyncQueue.Handler handler = HANDLERS.get(queueId);
        if (handler == null) return Result.failure();
        try (YSyncQueue queue = new YSyncQueue(journal(getApplicationContext(), queueId))) {
            queue.drain(handler, 32);
            return queue.pendingCount() > 0 ? Result.retry() : Result.success();
        } catch (IOException unavailable) {
            return Result.retry();
        }
    }
}
