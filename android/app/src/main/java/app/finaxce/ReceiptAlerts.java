package app.finaxce;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

final class ReceiptAlerts {
    static final String ACTION = "app.finaxce.receipts.OPEN";
    static final String EXTRA = "app.finaxce.receipts.KEY";
    private static final String CHANNEL = "jazzcash_receipts";

    private ReceiptAlerts() {}

    static boolean available(Context context) {
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        return manager.areNotificationsEnabled()
                && (channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE);
    }

    static void post(Context context, ReceiptInbox.Item item) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL, "JazzCash receipts", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("Prompts to add details or review JazzCash receipts");
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        manager.createNotificationChannel(channel);
        if (!available(context)) return;

        Intent edit = new Intent(context, MainActivity.class).setAction(ACTION)
                .setData(Uri.parse("finaxce://jazzcash/" + item.key))
                .putExtra(EXTRA, item.key)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open = PendingIntent.getActivity(context, 0, edit, PendingIntent.FLAG_IMMUTABLE);
        boolean posted = item.status == ReceiptInbox.Status.POSTED;
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_receipt_notice)
                .setContentTitle(posted ? "JazzCash entry added" : "JazzCash receipt needs review")
                .setContentText(posted ? "Tap to add what it was for." : "Tap to confirm the transaction details.")
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(open)
                .build();
        manager.notify(item.key, 1, notification);
    }

    static void clear(Context context, String key) {
        context.getSystemService(NotificationManager.class).cancel(key, 1);
    }
}
