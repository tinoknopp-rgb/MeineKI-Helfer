package io.github.tinoknopprgb.meinekihelfer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Startet den Helfer nach dem Booten der TV-Box automatisch. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (i != null && Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) {
            HelferService.starten(c);
        }
    }
}
