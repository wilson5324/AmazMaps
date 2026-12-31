package co.cruces.moto;

import android.annotation.SuppressLint;
import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.*;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONException;

/** Viaje en curso: lee el GPS, calcula la ruta y le responde al reloj. */
public final class ViajeService extends Service implements LocationListener {
    static volatile ViajeService activo;
    static volatile Medidor medidor = new Medidor();
    static volatile String error = "";
    /** Ruta que aceptaste en la vista previa: el viaje empieza con esa misma. */
    static volatile Ruta preparada;
    /** Ultimo trayecto guardado, para mostrar el resumen en la pantalla. */
    static volatile Trayectos.Trayecto terminado;
    static final String PARAR = "parar", LAT = "lat", LON = "lon", NOMBRE = "nombre", SIMULAR = "simular";
    private static final String CANAL = "viaje";
    private static final double VEL_SIMULADA = 35 / 3.6;

    final Velocidad velocidad = new Velocidad(); private final long fecha = System.currentTimeMillis();
    final Motor motor = new Motor(); private Voz voz; private boolean primeraRuta = true;
    private final String clave = Long.toHexString(new java.security.SecureRandom().nextLong());
    volatile String nombre = ""; volatile boolean simulado;
    private volatile String fase = "gps";
    private volatile boolean ocupado;
    private volatile Location ultima;
    private final Red.Lugar destino = new Red.Lugar();
    private double lat, lon, recorrido; private long intento; private Ruta ruta;
    private final ExecutorService red = Executors.newSingleThreadExecutor();
    private final Handler h = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock despierto; private PowerManager energia;

    @Override public IBinder onBind(Intent i) { return null; }

    @SuppressLint("MissingPermission")   // la actividad pide el permiso; si lo quitan, se captura abajo
    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i == null || PARAR.equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (activo != null) return START_NOT_STICKY;
        lat = i.getDoubleExtra(LAT, 0); lon = i.getDoubleExtra(LON, 0); nombre = String.valueOf(i.getStringExtra(NOMBRE));
        destino.nombre = nombre; destino.lat = lat; destino.lon = lon;
        simulado = i.getBooleanExtra(SIMULAR, false);
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CANAL, "Viaje en curso", NotificationManager.IMPORTANCE_LOW));
        PendingIntent abrir = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent parar = PendingIntent.getService(this, 1, new Intent(this, ViajeService.class).setAction(PARAR), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CANAL).setSmallIcon(R.drawable.ic_aviso).setOngoing(true)
                .setContentTitle((simulado ? "Simulando viaje a " : "Viaje a ") + nombre).setContentIntent(abrir)
                .addAction(new Notification.Action.Builder(null, "Terminar", parar).build()).build();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION); else startForeground(1, n);
            error = ""; medidor = new Medidor();
            Enlace.abrir(this);
            LocationManager lm = getSystemService(LocationManager.class);
            if (simulado) {
                for (String p : lm.getProviders(true)) {
                    Location l = lm.getLastKnownLocation(p);
                    if (l != null && (ultima == null || l.getTime() > ultima.getTime())) ultima = l;
                }
                if (ultima == null) { ultima = new Location("centro"); ultima.setLatitude(4.5981); ultima.setLongitude(-74.0758); }
                h.post(this::pasoSimulado);
            } else lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this, Looper.getMainLooper());
        } catch (IOException | RuntimeException e) {
            error = "No pude iniciar: " + e.getMessage(); stopSelf(); return START_NOT_STICKY;
        }
        voz = new Voz(this);
        energia = getSystemService(PowerManager.class);
        despierto = energia.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cruces:viaje");
        despierto.acquire(6 * 60 * 60 * 1000L);
        activo = this;
        return START_NOT_STICKY;
    }

    private void pasoSimulado() {
        if (activo != this) return;
        Ruta r = ruta;
        if (r == null) calcular(ultima);
        else if (!motor.llego()) {
            double[] p = r.en(recorrido); recorrido += VEL_SIMULADA; long ahora = SystemClock.elapsedRealtime();
            motor.mover(r.geo.lat(p[1]), r.geo.lon(p[0]), VEL_SIMULADA, 5, ahora);
            velocidad.agregar(r.geo.lat(p[1]), r.geo.lon(p[0]), VEL_SIMULADA, 5, ahora);
            decir(motor.hablar());
        }
        h.postDelayed(this::pasoSimulado, 1000);
    }

    @Override public void onLocationChanged(Location l) {
        ultima = l;
        velocidad.agregar(l.getLatitude(), l.getLongitude(), l.hasSpeed() ? l.getSpeed() : -1, l.hasAccuracy() ? l.getAccuracy() : 99,
                l.getElapsedRealtimeNanos() / 1_000_000);
        if (ruta == null) { if (l.getAccuracy() <= 50) calcular(l); return; }
        mover(l);
        if (motor.perdido()) calcular(l);
    }
    @Override public void onProviderDisabled(String p) { error = "La ubicación del teléfono está apagada."; }
    @Override public void onProviderEnabled(String p) { error = ""; }
    @Override public void onStatusChanged(String p, int s, Bundle b) { }

    private void mover(Location l) {
        long edad = Math.max(0, (SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos()) / 1_000_000);
        motor.mover(l.getLatitude(), l.getLongitude(), l.getSpeed(), l.getAccuracy(), SystemClock.elapsedRealtime() - edad);
        decir(motor.hablar());
    }
    private long informe = -10_000;
    /** Indicacion de la ruta. Si acaba de sonar un informe ("Ruta lista"), espera a que termine. */
    private void decir(String frase) {
        if (frase != null && voz != null && Voz.activada(this)) voz.decir(frase, SystemClock.elapsedRealtime() - informe < 4000);
    }
    private void informar(String frase) { decir(frase); informe = SystemClock.elapsedRealtime(); }
    Ruta ruta() { return ruta; }
    Red.Lugar destino() { return destino; }
    void callar() { if (voz != null) voz.callar(); }
    String problemaVoz() { return voz == null || !Voz.activada(this) ? "" : voz.problema; }

    /** Calcula o recalcula la ruta. Como maximo un intento cada 10 segundos. */
    private void calcular(Location desde) {
        long ahora = SystemClock.elapsedRealtime();
        if (ocupado || (intento > 0 && ahora - intento < 10_000)) return;
        ocupado = true; intento = ahora; fase = "calculando";
        if (!primeraRuta) informar("Recalculando la ruta");
        double rumbo = desde.hasBearing() && desde.getSpeed() > 2.5 ? desde.getBearing() : -1;
        red.execute(() -> {
            try {
                Red r = new Red(getCacheDir()); Ruta lista = preparada; preparada = null;
                Ruta nueva = lista != null ? lista : r.ruta(desde.getLatitude(), desde.getLongitude(), rumbo, lat, lon); Vias v = r.vias(nueva);
                h.post(() -> {
                    motor.poner(nueva, v); ruta = nueva; recorrido = 0; error = ""; ocupado = false;
                    if (primeraRuta) informar("Ruta lista. Son " + String.format(java.util.Locale.ROOT, "%.1f", nueva.largo / 1000).replace('.', ',') + " kilómetros");
                    primeraRuta = false;
                    if (!simulado && ultima != null) mover(ultima);
                });
            } catch (IOException | JSONException | RuntimeException e) {
                error = "No pude calcular la ruta. Revisa el internet; reintento en 10 s. (" + e.getMessage() + ")"; ocupado = false; fase = "sin_internet";
            }
        });
    }

    String posicion(Map<String, String> m) {
        long ahora = SystemClock.elapsedRealtime();
        medidor.posicion(ahora, 0, numero(m.get("viaje")), numero(m.get("cruce")), !energia.isInteractive());
        String e = estado((int) numero(m.get("v")), ahora);
        return e.substring(0, e.length() - 1) + ",\"k\":\"" + clave + "\"}";
    }
    /** Terminar desde el reloj. Solo quien recibio la clave de este viaje puede hacerlo, no una pagina web abierta en el telefono. */
    String terminar(Map<String, String> m) {
        if (!clave.equals(m.get("k"))) return "{\"ok\":0}";
        h.postDelayed(this::stopSelf, 500);   // primero sale la respuesta al reloj
        return "{\"ok\":1}";
    }
    String estado(int v, long ahora) { return ruta == null ? "{\"e\":\"" + fase + "\"}" : motor.posicion(v, ahora); }
    String mapa(Pantalla t) { medidor.cruceEnviado(); return motor.mapa(SystemClock.elapsedRealtime(), t); }

    private static long numero(String s) {
        try { return s == null ? -1 : Math.min(600_000, Long.parseLong(s)); } catch (NumberFormatException e) { return -1; }
    }

    @Override public void onDestroy() {
        if (activo == this && Trayectos.activado(this)) terminado = Trayectos.guardar(this, Trayectos.de(velocidad, nombre, simulado, fecha));
        activo = null; h.removeCallbacksAndMessages(null); red.shutdownNow();
        getSystemService(LocationManager.class).removeUpdates(this);
        if (voz != null) voz.cerrar();
        Enlace.cerrar(this);
        if (despierto != null && despierto.isHeld()) despierto.release();
        super.onDestroy();
    }
}
