package com.dymok.lauher;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;

/** Only the visible, unlocked panel requests a snapshot. No notification history. */
public final class DymokNotifications extends NotificationListenerService {
    // All listener callbacks run on the main thread since API 24.
    private static WeakReference<DymokNotifications> service = new WeakReference<>(null);
    private static WeakReference<ShadeActivity> panel = new WeakReference<>(null);

    static void attach(ShadeActivity activity) {
        panel = new WeakReference<>(activity);
    }

    static void detach(ShadeActivity activity) {
        if (panel.get() == activity) panel.clear();
    }

    private static void changed() {
        ShadeActivity active = panel.get();
        if (active != null) active.notificationsChanged();
    }

    @Override public void onListenerConnected() {
        service = new WeakReference<>(this);
        changed();
    }

    @Override public void onListenerDisconnected() {
        if (service.get() == this) {
            service.clear();
            changed();
        }
    }

    @Override public void onDestroy() {
        onListenerDisconnected();
        super.onDestroy();
    }

    @Override public void onNotificationPosted(StatusBarNotification ignored) { changed(); }
    @Override public void onNotificationRemoved(StatusBarNotification ignored) { changed(); }

    static boolean allowed(Context context) {
        ComponentName name = new ComponentName(context, DymokNotifications.class);
        try {
            if (Build.VERSION.SDK_INT >= 27) {
                NotificationManager nm = context.getSystemService(NotificationManager.class);
                return nm != null && nm.isNotificationListenerAccessGranted(name);
            }
            String enabled = Settings.Secure.getString(context.getContentResolver(),
                    "enabled_notification_listeners");
            if (enabled != null) {
                for (String item : enabled.split(":")) {
                    if (name.equals(ComponentName.unflattenFromString(item))) return true;
                }
            }
        } catch (RuntimeException ignored) { }
        return false;
    }

    static boolean unlocked(Context context) {
        KeyguardManager keyguard = context.getSystemService(KeyguardManager.class);
        PowerManager power = context.getSystemService(PowerManager.class);
        return power != null && power.isInteractive() && keyguard != null
                && !keyguard.isKeyguardLocked() && !keyguard.isDeviceLocked();
    }

    /** null means disconnected or unavailable, an empty list means no visible items. */
    static ArrayList<StatusBarNotification> current(ShadeActivity owner) {
        DymokNotifications listener = service.get();
        if (listener == null || panel.get() != owner || !unlocked(owner) || !allowed(owner)) return null;
        try {
            StatusBarNotification[] all = listener.getActiveNotifications();
            if (all == null) return null;
            Set<String> hidden = owner.prefs.getStringSet("hidden", Collections.emptySet());
            ArrayList<StatusBarNotification> shown = new ArrayList<>();
            for (StatusBarNotification item : all) {
                if (item == null || !Process.myUserHandle().equals(item.getUser())
                        || hidden.contains(item.getPackageName())
                        || owner.getPackageName().equals(item.getPackageName())) continue;
                Notification n = item.getNotification();
                if (n == null || n.visibility == Notification.VISIBILITY_SECRET
                        || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                shown.add(item);
            }
            Collections.sort(shown, (a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
            return shown;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** Only after an explicit tap on a clearable item's close button. */
    static boolean dismiss(ShadeActivity owner, String key) {
        ArrayList<StatusBarNotification> items = current(owner);
        DymokNotifications listener = service.get();
        if (items == null || listener == null) return false;
        for (StatusBarNotification item : items) {
            if (item.isClearable() && item.getKey().equals(key)) {
                try {
                    listener.cancelNotification(key);
                    return true;
                } catch (RuntimeException ignored) {
                    return false;
                }
            }
        }
        return false;
    }
}
