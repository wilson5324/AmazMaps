package co.cruces.moto;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.Locale;

/** Habla con la voz en espanol del telefono. Suena donde suena la musica: altavoz, audifonos o intercomunicador. */
final class Voz {
    static final String AJUSTE = "voz";
    static boolean activada(Context c) { return c.getSharedPreferences("cruces", Context.MODE_PRIVATE).getBoolean(AJUSTE, true); }

    private final Context contexto; private final AudioManager audio; private final AudioFocusRequest foco;
    private TextToSpeech tts; private boolean lista; private String pendiente, ultima = ""; private long turno, hablo = -60_000;
    volatile String problema = "";

    Voz(Context c) {
        contexto = c.getApplicationContext(); audio = contexto.getSystemService(AudioManager.class);
        AudioAttributes a = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        foco = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(a).build();
        tts = new TextToSpeech(contexto, estado -> preparar(estado, a));
    }

    private synchronized void preparar(int estado, AudioAttributes a) {
        if (tts == null) return;
        boolean hay = false;
        if (estado == TextToSpeech.SUCCESS) for (Locale l : new Locale[]{new Locale("es", "US"), new Locale("es", "MX"), new Locale("es", "CO"), new Locale("es", "ES"), new Locale("es")})
            if (tts.setLanguage(l) >= TextToSpeech.LANG_AVAILABLE) { hay = true; break; }
        if (!hay) { problema = "El teléfono no tiene voz en español. Descárgala en Ajustes, Texto a voz."; return; }
        tts.setAudioAttributes(a);
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { fin(id); }
            @Override public void onStop(String id, boolean cortada) { fin(id); }
            @Override public void onError(String id) { fin(id); }
        });
        lista = true;
        if (pendiente != null) { String p = pendiente; pendiente = null; decir(p); }
    }

    synchronized void decir(String frase) { decir(frase, false); }

    /** La frase nueva corta la anterior, o espera si esperar es true. No habla durante una llamada. */
    synchronized void decir(String frase, boolean esperar) {
        if (frase == null || tts == null) return;
        if (!lista) { pendiente = esperar && pendiente != null ? pendiente + ". " + frase : frase; return; }
        if (audio.getMode() != AudioManager.MODE_NORMAL) return;
        audio.requestAudioFocus(foco); ultima = "v" + ++turno;
        long ahora = SystemClock.elapsedRealtime(); boolean dormido = ahora - hablo > 8000; hablo = ahora;
        // Un intercomunicador en reposo se come el primer instante del sonido
        if (dormido) tts.playSilentUtterance(400, TextToSpeech.QUEUE_FLUSH, "silencio");
        if (tts.speak(frase, dormido || esperar ? TextToSpeech.QUEUE_ADD : TextToSpeech.QUEUE_FLUSH, null, ultima) != TextToSpeech.SUCCESS) audio.abandonAudioFocusRequest(foco);
    }

    private synchronized void fin(String id) { if (id.equals(ultima)) audio.abandonAudioFocusRequest(foco); }

    synchronized void callar() { pendiente = null; if (tts != null) tts.stop(); audio.abandonAudioFocusRequest(foco); }
    synchronized void cerrar() { callar(); if (tts != null) tts.shutdown(); tts = null; lista = false; }
}
