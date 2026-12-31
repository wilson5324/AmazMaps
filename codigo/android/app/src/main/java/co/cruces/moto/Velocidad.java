package co.cruces.moto;

import java.util.Locale;

/**
 * Velocidad del trayecto a partir de las posiciones del GPS.
 * El promedio cuenta solo el tiempo en movimiento: los semaforos y trancones no lo bajan.
 * La maxima exige dos lecturas seguidas y precisas, para que un salto del GPS no la infle.
 */
final class Velocidad {
    static final double MOVIMIENTO = 1.4;   // m/s, unos 5 km/h: por debajo se considera detenido
    private static final double PRECISION_RUTA = 30, PRECISION_MAXIMA = 20, IMPOSIBLE = 70;   // m, m, m/s (252 km/h)
    private static final long HUECO = 60_000;   // ms sin GPS tras los cuales no se une el tramo

    private double lat = Double.NaN, lon, anterior = -1;
    private long hora = -1, inicio = -1, fin = -1;
    private double distancia, enMovimiento, maxima;

    /** velocidad del GPS en m/s, o negativa si no la trae. precision en metros. ahora en ms. */
    synchronized void agregar(double la, double lo, double velocidad, double precision, long ahora) {
        if (precision > PRECISION_RUTA) return;
        if (inicio < 0) inicio = ahora;
        if (hora < 0 || ahora - hora > HUECO) { poner(la, lo, ahora, -1); return; }
        double dt = (ahora - hora) / 1000.0;
        if (dt <= 0) return;
        double d = metros(lat, lon, la, lo), v = velocidad >= 0 ? velocidad : d / dt;
        if (d / dt > IMPOSIBLE || v > IMPOSIBLE) return;   // salto del GPS: se descarta esta lectura
        fin = ahora;
        if (v >= MOVIMIENTO) { distancia += d; enMovimiento += dt; }
        double buena = precision <= PRECISION_MAXIMA ? v : -1;
        if (buena >= 0 && anterior >= 0) maxima = Math.max(maxima, Math.min(buena, anterior));
        poner(la, lo, ahora, buena);
    }

    private void poner(double la, double lo, long ahora, double v) { lat = la; lon = lo; hora = ahora; anterior = v; }

    synchronized double distancia() { return distancia; }
    synchronized double maxima() { return maxima; }
    synchronized double promedio() { return enMovimiento < 1 ? 0 : distancia / enMovimiento; }
    /** Segundos desde la primera hasta la ultima lectura. */
    synchronized double duracion() { return inicio < 0 || fin < inicio ? 0 : (fin - inicio) / 1000.0; }
    synchronized double enMovimiento() { return enMovimiento; }

    // Espacio que no separa el numero de su unidad al partir la linea
    static String kmh(double ms) { return Math.round(ms * 3.6) + "\u00A0km/h"; }

    static double metros(double la1, double lo1, double la2, double lo2) {
        double r = 6_371_000, f1 = Math.toRadians(la1), f2 = Math.toRadians(la2), df = f2 - f1, dl = Math.toRadians(lo2 - lo1);
        double a = Math.sin(df / 2) * Math.sin(df / 2) + Math.cos(f1) * Math.cos(f2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    @Override public synchronized String toString() {
        return String.format(Locale.ROOT, "%.0f m en %.0f s, promedio %s, maxima %s", distancia, enMovimiento, kmh(promedio()), kmh(maxima));
    }
}
