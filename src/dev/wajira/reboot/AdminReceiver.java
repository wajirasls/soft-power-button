package dev.wajira.reboot;

import android.app.admin.DeviceAdminReceiver;

/** Device admin receiver, needed so the app can become Device Owner via ADB. */
public class AdminReceiver extends DeviceAdminReceiver {
}
