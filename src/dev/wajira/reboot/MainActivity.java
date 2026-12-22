package dev.wajira.reboot;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {

    private static final int ACTION_SHUTDOWN = 1;
    private static final int ACTION_REBOOT = 2;

    private TextView status;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        int pad = dp(24);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(Color.parseColor("#121214"));

        TextView title = new TextView(this);
        title.setText("Power Controls");
        title.setTextColor(Color.WHITE);
        title.setTextSize(32);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Shut down or restart this tablet");
        subtitle.setTextColor(Color.parseColor("#9A9AA2"));
        subtitle.setTextSize(16);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(8);
        subLp.bottomMargin = dp(48);
        root.addView(subtitle, subLp);

        Button shutdown = makeButton("SHUT DOWN", "#E5383B");
        root.addView(shutdown);
        shutdown.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                confirm("Shut down tablet?", "The tablet will power off.", ACTION_SHUTDOWN);
            }
        });

        Button reboot = makeButton("RESTART", "#2B2B30");
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnLp.topMargin = dp(12);
        root.addView(reboot, btnLp);
        reboot.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                confirm("Restart tablet?", "The tablet will reboot.", ACTION_REBOOT);
            }
        });

        status = new TextView(this);
        status.setTextColor(Color.parseColor("#9A9AA2"));
        status.setTextSize(13);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(32), 0, 0);
        root.addView(status);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private Button makeButton(String label, String color) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(20);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(color));
        bg.setCornerRadius(dp(16));
        b.setBackground(bg);
        int hPad = dp(20), vPad = dp(18);
        b.setPadding(hPad, vPad, hPad, vPad);
        return b;
    }

    private void refreshStatus() {
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        boolean owner = dpm != null && dpm.isDeviceOwnerApp(getPackageName());
        StringBuilder sb = new StringBuilder();
        sb.append("Accessibility: ").append(isAccessibilityEnabled() ? "on \u2713" : "off");
        if (owner) sb.append("  \u00b7  Device Owner \u2713");
        sb.append("\nShutdown: needs accessibility or root  \u00b7  Restart: accessibility, root or Device Owner");
        status.setText(sb.toString());
    }

    private boolean isAccessibilityEnabled() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return enabled != null && enabled.toLowerCase()
                .contains((getPackageName() + "/").toLowerCase());
    }

    private void confirm(String title, String msg, final int action) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("Yes", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { attempt(action); }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void attempt(final int action) {
        ui.post(new Runnable() {
            @Override public void run() { status.setText("Working\u2026"); }
        });
        new Thread(new Runnable() {
            @Override public void run() {
                final String result = action == ACTION_SHUTDOWN ? tryRootShutdown() : tryRootReboot();
                if (result == null) return; // device is going down
                ui.post(new Runnable() {
                    @Override public void run() { useAccessibilityOrFail(action, result); }
                });
            }
        }).start();
    }

    private void useAccessibilityOrFail(int action, String reason) {
        if (isAccessibilityEnabled()) {
            String[] targets = action == ACTION_SHUTDOWN
                    ? PowerAccessService.TARGET_SHUTDOWN
                    : PowerAccessService.TARGET_RESTART;
            if (PowerAccessService.requestPowerMenu(targets)) {
                status.setText("Power menu opened \u2013 selecting the entry\u2026");
                return;
            }
        }
        showFailure(reason, action);
    }

    /** Returns null if root accepted the command. */
    private String tryRootShutdown() {
        if (runQuietly(new String[]{"su", "-c", "reboot -p"})) return null;
        if (runQuietly(new String[]{"su", "0", "reboot", "-p"})) return null;
        return "No root access (or it was denied).";
    }

    /** Returns null if something accepted the command. */
    private String tryRootReboot() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            DevicePolicyManager dpm =
                    (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
            if (dpm != null && dpm.isDeviceOwnerApp(getPackageName())) {
                try {
                    dpm.reboot(null);
                    return null;
                } catch (Exception ignored) {
                }
            }
        }
        if (runQuietly(new String[]{"su", "-c", "reboot"})) return null;
        if (runQuietly(new String[]{"reboot"})) return null;
        return "No root access (or it was denied).";
    }

    private boolean runQuietly(String[] cmd) {
        try {
            Process p = Runtime.getRuntime().exec(cmd);
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private void showFailure(String reason, int action) {
        status.setText("");
        String msg = reason + "\n\n"
                + "Enable the Rebooter accessibility service and it can open the power menu "
                + "and tap the entry for you.\n\n"
                + "On newer Android versions sideloaded apps are blocked from accessibility "
                + "until you allow it: App info \u2192 \u22ee \u2192 \"Allow restricted settings\".";
        if (action == ACTION_SHUTDOWN) {
            msg += "\n\nWith root, shutdown also works directly.";
        }
        new AlertDialog.Builder(this)
                .setTitle("Not permitted")
                .setMessage(msg)
                .setPositiveButton("Open accessibility settings",
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                            }
                        })
                .setNegativeButton("Close", null)
                .show();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
