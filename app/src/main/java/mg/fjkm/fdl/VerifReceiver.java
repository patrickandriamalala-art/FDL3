package mg.fjkm.fdl;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Reçoit l'alarme horaire et vérifie s'il y a un nouveau message pour tous. */
public class VerifReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        final PendingResult resultat = goAsync();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Verif.controler(app);
                } finally {
                    resultat.finish();
                }
            }
        }).start();
    }
}
