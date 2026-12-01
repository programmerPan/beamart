package com.tufting.projectionstudio;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        try { RugBeamService.start(context); } catch (Exception ignored) {}
        Intent launch = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { context.startActivity(launch); } catch (Exception ignored) { /* OEM/device-owner builds may allow this. */ }
    }
}
