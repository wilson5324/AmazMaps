package co.cruces.moto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Acumula las medidas de la prueba. Los tiempos van en milisegundos. */
final class Medidor {
    static final long CORTE = 3000;
    private final List<Long> demoras = new ArrayList<>();
    private final List<Long> dibujados = new ArrayList<>();
    private long ultima = -1, peorCorte, total, apagada, cortes, cortesApagada, enviados, sinLlegar;
    private boolean ultimaApagada;

    /** edad: antiguedad del GPS, o -1 sin GPS. viaje y cruce: lo que midio el reloj, o -1. */
    synchronized void posicion(long ahora, long edad, long viaje, long cruce, boolean pantallaApagada) {
        if (ultima >= 0) {
            long hueco = ahora - ultima;
            peorCorte = Math.max(peorCorte, hueco);
            if (hueco > CORTE) { cortes++; if (pantallaApagada || ultimaApagada) cortesApagada++; }
        }
        ultima = ahora; ultimaApagada = pantallaApagada; total++;
        if (pantallaApagada) apagada++;
        if (viaje >= 0 && edad >= 0) demoras.add(edad + viaje / 2);
        // El reloj informa el viaje de la peticion anterior; -1 significa que no le llego la respuesta
        if (viaje < 0 && total > 1) sinLlegar++;
        if (cruce >= 0) dibujados.add(cruce);
    }

    synchronized void cruceEnviado() { enviados++; }

    synchronized long desdeUltima(long ahora) { return ultima < 0 ? -1 : ahora - ultima; }

    synchronized String resumen() {
        if (total == 0) return "";
        StringBuilder s = new StringBuilder();
        s.append("Posiciones enviadas: ").append(total).append('\n');
        s.append("  con pantalla apagada: ").append(apagada).append('\n');
        s.append("  que no llegaron al reloj: ").append(sinLlegar).append('\n');
        if (!demoras.isEmpty()) {
            s.append("Retraso del Bluetooth: ").append(seg(percentil(demoras, 0.5))).append('\n');
            s.append("  en los peores casos: ").append(seg(percentil(demoras, 0.95))).append('\n');
        }
        s.append("Cortes de más de 3 s: ").append(cortes).append(" (").append(cortesApagada).append(" con pantalla apagada)\n");
        s.append("Corte más largo: ").append(seg(peorCorte)).append('\n');
        s.append("Mapas enviados: ").append(enviados).append(", dibujados: ").append(dibujados.size());
        if (!dibujados.isEmpty()) s.append("\n  normal ").append(seg(percentil(dibujados, 0.5))).append(", el peor ").append(seg(Collections.max(dibujados)));
        return s.toString();
    }

    private static long percentil(List<Long> l, double p) {
        List<Long> o = new ArrayList<>(l); Collections.sort(o);
        return o.get((int) ((o.size() - 1) * p));
    }

    private static String seg(long ms) { return String.format(Locale.ROOT, "%.1f s", ms / 1000.0); }
}
