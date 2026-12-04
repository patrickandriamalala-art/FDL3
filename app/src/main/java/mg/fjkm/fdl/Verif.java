package mg.fjkm.fdl;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Vérification en arrière-plan (environ une fois par heure) : si les responsables ont publié un nouveau
 * message pour tous (« hafatra »), une notification s'affiche même si l'application est fermée.
 * Android peut retarder cette vérification (économie de batterie) ; à l'ouverture de l'application,
 * le message s'affiche de toute façon en fenêtre.
 */
final class Verif {

    static final String ACTION = "mg.fjkm.fdl.VERIF";
    static final String CANAL = "annonces";
    private static final int ID_ALARME = 7001;
    private static final int ID_NOTIF = 9001;
    private static final String PREFS = "fdl";
    private static final String CLE = "hafatra_notifie";

    private Verif() {
    }

    private static int immuable() {
        return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    }

    /** Programme (ou remet en place) la vérification périodique. */
    static void programmer(Context c) {
        Intent i = new Intent(c, VerifReceiver.class);
        i.setAction(ACTION);
        PendingIntent pi = PendingIntent.getBroadcast(c, ID_ALARME, i, PendingIntent.FLAG_UPDATE_CURRENT | immuable());
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + AlarmManager.INTERVAL_HOUR,
                AlarmManager.INTERVAL_HOUR, pi);
    }

    private static void creerCanal(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CANAL,
                    Langue.t(c, "Messages pour tous", "Hafatra ho an'ny rehetra"),
                    NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(ch);
        }
    }

    /** Appelé en arrière-plan (hors thread principal). Ne fait rien en cas d'échec réseau. */
    static void controler(Context c) {
        try {
            String actuel = Stockage.lire(c);
            if (actuel.isEmpty()) {
                return;
            }
            String source = new JSONObject(actuel).optString("source", "");
            if (source.isEmpty()) {
                return;
            }
            String corps = Reseau.lire(source + (source.indexOf('?') < 0 ? "?" : "&") + "t=" + System.currentTimeMillis());
            String json = Stockage.extraire(corps);
            if (json == null) {
                return;
            }
            JSONObject h = new JSONObject(json).optJSONObject("hafatra");
            if (h == null) {
                return;
            }
            String texte = h.optString("t", "").trim();
            String id = h.optString("id", texte);
            String jusqu = h.optString("jusqu", "");
            if (texte.isEmpty()) {
                return;
            }
            String aujourdhui = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            if (!jusqu.isEmpty() && jusqu.compareTo(aujourdhui) < 0) {
                return;
            }
            if (id.equals(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CLE, ""))) {
                return;
            }
            afficher(c, texte);
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLE, id).apply();
        } catch (Exception e) {
            // vérification impossible cette fois : on réessaiera à la prochaine
        }
    }

    private static void afficher(Context c, String texte) {
        creerCanal(c);
        Intent ouvrir = new Intent(c, MainActivity.class);
        ouvrir.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, ID_NOTIF, ouvrir, PendingIntent.FLAG_UPDATE_CURRENT | immuable());

        Notification.Builder nb;
        if (Build.VERSION.SDK_INT >= 26) {
            nb = new Notification.Builder(c, CANAL);
        } else {
            nb = new Notification.Builder(c);
            nb.setPriority(Notification.PRIORITY_HIGH);
            nb.setDefaults(Notification.DEFAULT_ALL);
        }
        nb.setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(Langue.t(c, "Message FDL", "Hafatra FDL"))
                .setContentText(texte.split("\n")[0])
                .setStyle(new Notification.BigTextStyle().bigText(texte))
                .setContentIntent(pi)
                .setAutoCancel(true);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.notify(ID_NOTIF, nb.build());
    }
}
