package co.cruces.moto;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.view.KeyEvent;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/** Control de la musica del telefono desde el reloj. Sin el permiso funciona igual, pero no se sabe que cancion suena. */
final class Musica {
    private static final int LARGO = 60;

    static boolean permitido(Context c) { return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(new ComponentName(c, PermisoCancion.class)); }

    /** La app que suena, o la ultima que sono. null si no hay o si falta el permiso. */
    private static MediaController sesion(Context c) {
        if (!permitido(c)) return null;
        try {
            List<MediaController> l = c.getSystemService(MediaSessionManager.class).getActiveSessions(new ComponentName(c, PermisoCancion.class));
            for (MediaController m : l) if (suena(m)) return m;
            return l.isEmpty() ? null : l.get(0);
        } catch (SecurityException e) { return null; }   // se acaba de quitar el permiso
    }
    private static boolean suena(MediaController m) { PlaybackState s = m.getPlaybackState(); return s != null && (s.getState() == PlaybackState.STATE_PLAYING || s.getState() == PlaybackState.STATE_BUFFERING); }

    static String estado(Context c) {
        AudioManager a = c.getSystemService(AudioManager.class); MediaController m = sesion(c);
        String titulo = "", artista = "";
        MediaMetadata d = m == null ? null : m.getMetadata();
        if (d != null) { titulo = texto(d, MediaMetadata.METADATA_KEY_TITLE); artista = texto(d, MediaMetadata.METADATA_KEY_ARTIST); }
        int max = Math.max(1, a.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        return json(m != null ? suena(m) : a.isMusicActive(), titulo, artista, Math.round(100f * a.getStreamVolume(AudioManager.STREAM_MUSIC) / max));
    }
    private static String texto(MediaMetadata d, String clave) { String s = d.getString(clave); return s == null ? "" : s; }

    /** p: 1 si suena; t: cancion; a: artista; v: volumen de 0 a 100. */
    static String json(boolean suena, String titulo, String artista, int volumen) {
        try { return new JSONObject().put("p", suena ? 1 : 0).put("t", corto(titulo)).put("a", corto(artista)).put("v", volumen).toString(); }
        catch (JSONException e) { return "{}"; }
    }
    private static String corto(String s) { s = s.trim(); return s.length() <= LARGO ? s : s.substring(0, LARGO - 1).trim() + "…"; }

    /** Hace lo que pide el reloj y responde como quedo. Una orden vacia solo pregunta. */
    static String mandar(Context c, String orden) {
        AudioManager a = c.getSystemService(AudioManager.class); MediaController m = sesion(c);
        MediaController.TransportControls t = m == null ? null : m.getTransportControls();
        try {
            switch (orden == null ? "" : orden) {
                case "play": if (t == null) tecla(a, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); else if (suena(m)) t.pause(); else t.play(); break;
                case "sig": if (t == null) tecla(a, KeyEvent.KEYCODE_MEDIA_NEXT); else t.skipToNext(); break;
                case "ant": if (t == null) tecla(a, KeyEvent.KEYCODE_MEDIA_PREVIOUS); else t.skipToPrevious(); break;
                case "mas": a.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0); break;
                case "menos": a.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0); break;
                default: return estado(c);
            }
        } catch (SecurityException e) { /* el telefono no lo permite ahora, por ejemplo en No molestar */ }
        SystemClock.sleep(300);   // la app de musica tarda un momento en cambiar
        return estado(c);
    }

    /** Como el boton de unos audifonos: Android la entrega a la ultima app de musica. */
    private static void tecla(AudioManager a, int k) { a.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, k)); a.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, k)); }
}
