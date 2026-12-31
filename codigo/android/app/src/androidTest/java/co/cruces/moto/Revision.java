package co.cruces.moto;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import java.io.File;
import java.util.Locale;

/** Revisa en el telefono, sin sonido ni pantalla, el buscador de direcciones y la voz en espanol. */
public final class Revision extends Instrumentation {
    private boolean pantallas;
    @Override public void onCreate(Bundle b) { super.onCreate(b); pantallas = b.containsKey("pantallas"); start(); }
    @Override public void onStart() {
        if (pantallas) { pantallas(); return; }
        StringBuilder o = new StringBuilder("\n");
        for (String q : new String[]{"Cra. 7 # 40-62", "Cl. 16 # 5-41", "Cl. 26 # 59-51, Bogotá", "Cra. 15 # 124-30, Usaquén, Bogotá, DC, BOGOTA, DC", "Cl. 128 # 999-99"}) {
            long t = SystemClock.elapsedRealtime(); o.append("== ").append(q).append('\n');
            for (Red.Lugar l : Ubicador.buscar(getTargetContext(), q, 4.65, -74.1)) o.append("   ").append(l.nombre).append(" | ").append(l.detalle).append(" | ").append(l.lat).append(',').append(l.lon).append('\n');
            o.append("   ").append(SystemClock.elapsedRealtime() - t).append(" ms\n");
        }
        int[] estado = {-99}; TextToSpeech t = new TextToSpeech(getTargetContext(), s -> estado[0] = s);
        for (int i = 0; i < 50 && estado[0] == -99; i++) SystemClock.sleep(200);
        o.append("voz: inicio ").append(estado[0]).append(", motor ").append(t.getDefaultEngine());
        for (String p : new String[]{"US", "MX", "CO", "ES"}) o.append(", es-").append(p).append(' ').append(t.isLanguageAvailable(new Locale("es", p)));
        t.setLanguage(new Locale("es", "US")); File f = new File(getTargetContext().getCacheDir(), "voz.wav"); long ini = SystemClock.elapsedRealtime();
        t.synthesizeToFile("En 300 metros, en la rotonda, toma la cuarta salida hacia la Avenida Calle 3", null, f, "x");
        for (int i = 0; i < 40 && (t.isSpeaking() || f.length() < 1000); i++) SystemClock.sleep(200);
        o.append("\naudio ").append(f.length()).append(" bytes en ").append(SystemClock.elapsedRealtime() - ini).append(" ms\n"); f.delete(); t.shutdown();
        Bundle b = new Bundle(); b.putString("stream", o.toString()); finish(Activity.RESULT_OK, b);
    }

    private interface Paso { void dar() throws Exception; }
    private MainActivity a; private final StringBuilder nota = new StringBuilder("\n");

    /** Recorre la app con una ubicacion publica y guarda una imagen de cada pantalla. */
    private void pantallas() {
        android.content.SharedPreferences m = getTargetContext().getSharedPreferences("cruces", 0);
        String antes = m.getString("recientes", null), viajes = m.getString("trayectos", null); boolean voz = m.getBoolean(Voz.AJUSTE, true), vel = m.getBoolean(Trayectos.AJUSTE, true);
        android.location.Location l = new android.location.Location("prueba"); l.setLatitude(4.5981); l.setLongitude(-74.0760); l.setAccuracy(5);
        l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos()); MainActivity.fija = l;
        m.edit().putBoolean(Voz.AJUSTE, false).putBoolean(Trayectos.AJUSTE, true).putString("recientes", "[{\"n\":\"Unicentro\",\"d\":\"Avenida Carrera 15, Usaquén, Bogotá\",\"a\":4.7021592,\"o\":-74.0412813},"
                + "{\"n\":\"Cl. 16 # 5-41\",\"d\":\"Santa Fé, Bogotá\",\"a\":4.6019726,\"o\":-74.0717638},{\"n\":\"Universidad Javeriana\",\"d\":\"Carrera 7, Bogotá\",\"a\":4.6287061,\"o\":-74.0636499}]").commit();
        try {
            a = (MainActivity) startActivitySync(new android.content.Intent(getTargetContext(), MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
            paso(() -> { a.setShowWhenLocked(true); a.setTurnScreenOn(true); a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); });
            foto("1inicio", 9000);
            paso(() -> { ((android.widget.EditText) campo("buscador")).setText("Hospital San Ignacio"); java.lang.reflect.Method b = MainActivity.class.getDeclaredMethod("buscar"); b.setAccessible(true); b.invoke(a); });
            foto("2busqueda", 5000);
            Red.Lugar d = new Red.Lugar(); d.nombre = "Parque Metropolitano Simón Bolívar"; d.detalle = "Teusaquillo, Bogotá"; d.lat = 4.6587491; d.lon = -74.094133;
            paso(() -> a.elegido(d)); foto("3previa", 8000);
            paso(() -> a.configuracion(true)); foto("4config", 1500); paso(() -> a.abrirPagina(MainActivity.RELOJ)); foto("4reloj", 1000);
            paso(() -> { a.configuracion(false); MainActivity.simular = true; a.iniciar(); }); foto("5viaje", 16000);
            paso(() -> { a.configuracion(true); a.abrirPagina(MainActivity.DESARROLLO); }); foto("6config", 25000);
            paso(() -> { a.configuracion(false); a.stopService(new android.content.Intent(a, ViajeService.class)); }); foto("7fin", 4000);
            nota.append("trayectos: ").append(m.getString("trayectos", "")).append('\n');
            paso(() -> { a.configuracion(true); a.abrirPagina(MainActivity.TRAYECTOS); }); foto("8trayectos", 2500);
        } catch (Throwable e) { nota.append(android.util.Log.getStackTraceString(e)); }
        getTargetContext().stopService(new android.content.Intent(getTargetContext(), ViajeService.class)); MainActivity.simular = false; MainActivity.fija = null;
        android.content.SharedPreferences.Editor e = m.edit().putBoolean(Voz.AJUSTE, voz).putBoolean(Trayectos.AJUSTE, vel);
        if (viajes == null) e.remove("trayectos"); else e.putString("trayectos", viajes); if (antes == null) e.remove("recientes"); else e.putString("recientes", antes); e.commit();
        if (a != null) runOnMainSync(() -> a.finishAndRemoveTask());
        SystemClock.sleep(500); Bundle b = new Bundle(); b.putString("stream", nota.toString()); finish(Activity.RESULT_OK, b);
    }
    private Object campo(String n) throws Exception { java.lang.reflect.Field f = MainActivity.class.getDeclaredField(n); f.setAccessible(true); return f.get(a); }
    private void paso(Paso p) { runOnMainSync(() -> { try { p.dar(); } catch (Exception e) { nota.append(android.util.Log.getStackTraceString(e)); } }); }
    private void foto(String n, long espera) throws Exception {
        SystemClock.sleep(espera);
        boolean frente = a.hasWindowFocus(); android.graphics.Bitmap[] dib = {null};
        // Con el telefono bloqueado solo se dibujan los paneles, sin el mapa
        if (!frente) paso(() -> {
            android.view.View v = (android.view.View) campo("raiz"); int w = 1080, alto = 2340;
            for (int i = 0; i < 2; i++) { v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, 1 << 30), android.view.View.MeasureSpec.makeMeasureSpec(alto, 1 << 30)); v.layout(0, 0, w, alto); }
            dib[0] = android.graphics.Bitmap.createBitmap(w, alto, android.graphics.Bitmap.Config.ARGB_8888); android.graphics.Canvas c = new android.graphics.Canvas(dib[0]); c.drawColor(0xFF9FB8A5); v.draw(c);
        });
        android.graphics.Bitmap b = frente ? getUiAutomation().takeScreenshot() : dib[0]; if (b == null) { nota.append(n).append(": sin imagen\n"); return; }
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(new File(getTargetContext().getFilesDir(), n + ".png"))) { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o); }
        nota.append(n).append(frente ? " ok\n" : " solo paneles\n");
    }
}
