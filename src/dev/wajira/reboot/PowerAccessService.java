package dev.wajira.reboot;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayDeque;
import java.util.List;

/**
 * Accessibility service that opens the system power menu and clicks
 * "Power off" / "Restart" for the user. Only acts right after the app
 * requested it (time-gated), never on its own.
 */
public class PowerAccessService extends AccessibilityService {

    public static final String[] TARGET_SHUTDOWN = {"power off", "shut down", "turn off", "poweroff"};
    public static final String[] TARGET_RESTART = {"restart", "reboot"};

    private static PowerAccessService sInstance;
    private static long sRequestedAt = 0;
    private static String[] sTargets = new String[0];
    private static boolean sClickedOnce = false;

    public static PowerAccessService getInstance() {
        return sInstance;
    }

    /** Opens the power menu and arms the auto-click. Returns false if not connected. */
    public static boolean requestPowerMenu(String[] targets) {
        PowerAccessService s = sInstance;
        if (s == null) return false;
        sTargets = targets;
        sClickedOnce = false;
        sRequestedAt = SystemClock.elapsedRealtime();
        return s.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        sInstance = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        sInstance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (sRequestedAt == 0) return;
        long age = SystemClock.elapsedRealtime() - sRequestedAt;
        if (age > 15000) {
            sRequestedAt = 0;
            return;
        }
        List<AccessibilityWindowInfo> windows = getWindows();
        if (windows != null) {
            for (int i = 0; i < windows.size(); i++) {
                AccessibilityNodeInfo root = windows.get(i).getRoot();
                if (root != null && tryClick(root, age)) return;
            }
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) tryClick(root, age);
    }

    private boolean tryClick(AccessibilityNodeInfo root, long age) {
        // Second step: confirmation dialog ("OK") - only if this window talks about power.
        if (sClickedOnce && age < 8000
                && containsAny(root, new String[]{"power", "shut down", "restart", "reboot"})) {
            if (findAndClick(root, new String[]{"ok", "yes"})) return true;
        }
        // First step: the menu entry itself.
        if (findAndClick(root, sTargets)) {
            sClickedOnce = true;
            return true;
        }
        return false;
    }

    private boolean containsAny(AccessibilityNodeInfo root, String[] needles) {
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<AccessibilityNodeInfo>();
        q.add(root);
        while (!q.isEmpty()) {
            AccessibilityNodeInfo n = q.poll();
            if (matches(n, needles)) return true;
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) q.add(c);
            }
        }
        return false;
    }

    private boolean findAndClick(AccessibilityNodeInfo root, String[] needles) {
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<AccessibilityNodeInfo>();
        q.add(root);
        while (!q.isEmpty()) {
            AccessibilityNodeInfo n = q.poll();
            if (matches(n, needles)) {
                AccessibilityNodeInfo clickable = n;
                while (clickable != null && !clickable.isClickable()) {
                    clickable = clickable.getParent();
                }
                if (clickable != null
                        && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true;
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) q.add(c);
            }
        }
        return false;
    }

    private boolean matches(AccessibilityNodeInfo n, String[] needles) {
        CharSequence text = n.getText();
        CharSequence desc = n.getContentDescription();
        String hay = ((text == null ? "" : text.toString()) + " "
                + (desc == null ? "" : desc.toString())).toLowerCase();
        if (hay.trim().isEmpty()) return false;
        for (String needle : needles) {
            if (hay.contains(needle)) return true;
        }
        return false;
    }

    @Override
    public void onInterrupt() {
    }
}
