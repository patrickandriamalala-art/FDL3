package mg.fjkm.fdl;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.TimeZone;

/** Ajoute les participations dans le calendrier du téléphone (avec alarmes). */
final class Calendrier {

    private static final String PREFS = "fdl";
    private static final String CLE = "cal_ids";

    private Calendrier() {
    }

    /**
     * json = [{"cle","titre","description","debut"(ms),"fin"(ms),"alarmes":[minutes avant]}, ...]
     * Les événements ajoutés la fois précédente sont d'abord supprimés (pas de doublon).
     *
     * @return nombre d'événements ajoutés, ou -1 s'il n'existe aucun calendrier modifiable
     */
    static int ajouter(Context c, String json) throws Exception {
        ContentResolver cr = c.getContentResolver();
        long calendrier = calendrierModifiable(cr);
        if (calendrier < 0) {
            return -1;
        }
        supprimerAnciens(c, cr);

        JSONArray arr = new JSONArray(json);
        JSONArray ids = new JSONArray();
        String fuseau = TimeZone.getDefault().getID();
        int n = 0;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            ContentValues v = new ContentValues();
            v.put(CalendarContract.Events.CALENDAR_ID, calendrier);
            v.put(CalendarContract.Events.TITLE, o.getString("titre"));
            v.put(CalendarContract.Events.DESCRIPTION, o.optString("description", ""));
            v.put(CalendarContract.Events.DTSTART, o.getLong("debut"));
            v.put(CalendarContract.Events.DTEND, o.getLong("fin"));
            v.put(CalendarContract.Events.EVENT_TIMEZONE, fuseau);
            v.put(CalendarContract.Events.HAS_ALARM, 1);
            v.put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_FREE);
            Uri u = cr.insert(CalendarContract.Events.CONTENT_URI, v);
            if (u == null) {
                continue;
            }
            long id = ContentUris.parseId(u);
            ids.put(id);
            n++;
            JSONArray alarmes = o.optJSONArray("alarmes");
            if (alarmes != null) {
                for (int k = 0; k < alarmes.length(); k++) {
                    ContentValues r = new ContentValues();
                    r.put(CalendarContract.Reminders.EVENT_ID, id);
                    r.put(CalendarContract.Reminders.MINUTES, alarmes.getInt(k));
                    r.put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT);
                    cr.insert(CalendarContract.Reminders.CONTENT_URI, r);
                }
            }
        }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLE, ids.toString()).apply();
        return n;
    }

    /** Premier calendrier visible dans lequel on peut écrire (le principal en priorité). */
    private static long calendrierModifiable(ContentResolver cr) {
        Cursor cur = cr.query(CalendarContract.Calendars.CONTENT_URI,
                new String[]{CalendarContract.Calendars._ID},
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL + " >= ? AND " + CalendarContract.Calendars.VISIBLE + " = 1",
                new String[]{String.valueOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR)},
                CalendarContract.Calendars.IS_PRIMARY + " DESC, " + CalendarContract.Calendars._ID + " ASC");
        if (cur == null) {
            return -1;
        }
        try {
            return cur.moveToFirst() ? cur.getLong(0) : -1;
        } finally {
            cur.close();
        }
    }

    private static void supprimerAnciens(Context c, ContentResolver cr) {
        try {
            JSONArray anciens = new JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CLE, "[]"));
            for (int i = 0; i < anciens.length(); i++) {
                cr.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, anciens.getLong(i)), null, null);
            }
        } catch (Exception e) {
            // anciens événements introuvables : rien à supprimer
        }
    }
}
