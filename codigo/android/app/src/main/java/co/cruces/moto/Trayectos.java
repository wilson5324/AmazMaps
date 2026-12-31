package co.cruces.moto;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Trayectos terminados con su velocidad, guardados solo en este telefono. */
final class Trayectos {
    static final String AJUSTE = "guardar_velocidad";
    private static final String CLAVE = "trayectos";
    private static final int MAXIMO = 100;
    static final double MINIMO = 200;   // m: un viaje mas corto no se guarda

    static final class Trayecto {
        long fecha; String destino = ""; boolean simulado; double distancia, duracion, enMovimiento, promedio, maxima;

        String titulo() { return destino + (simulado ? " (simulación)" : ""); }
        String fecha() { return new SimpleDateFormat("EEE d MMM, h:mm a", new Locale("es", "CO")).format(new Date(fecha)); }
        String velocidades() { return "Prom. " + Velocidad.kmh(promedio) + "  ·  Máx. " + Velocidad.kmh(maxima); }
        String detalle() { return (simulado ? "Simulación  ·  " : "") + fecha() + "  ·  " + recorrido(); }
        String recorrido() { return Ruta.distancia(distancia) + " en " + Ruta.duracion(duracion); }

        JSONObject json() throws JSONException {
            return new JSONObject().put("f", fecha).put("n", destino).put("s", simulado).put("d", distancia).put("t", duracion)
                    .put("m", enMovimiento).put("p", promedio).put("x", maxima);
        }
        static Trayecto de(JSONObject o) {
            Trayecto t = new Trayecto(); t.fecha = o.optLong("f"); t.destino = o.optString("n"); t.simulado = o.optBoolean("s");
            t.distancia = o.optDouble("d", 0); t.duracion = o.optDouble("t", 0); t.enMovimiento = o.optDouble("m", 0);
            t.promedio = o.optDouble("p", 0); t.maxima = o.optDouble("x", 0); return t;
        }
    }

    private static SharedPreferences memoria(Context c) { return c.getSharedPreferences("cruces", Context.MODE_PRIVATE); }
    static boolean activado(Context c) { return memoria(c).getBoolean(AJUSTE, true); }

    static Trayecto de(Velocidad v, String destino, boolean simulado, long fecha) {
        Trayecto t = new Trayecto(); t.fecha = fecha; t.destino = destino; t.simulado = simulado;
        t.distancia = v.distancia(); t.duracion = v.duracion(); t.enMovimiento = v.enMovimiento(); t.promedio = v.promedio(); t.maxima = v.maxima();
        return t;
    }

    /** Devuelve el trayecto guardado, o null si fue muy corto. El mas reciente queda primero. */
    static synchronized Trayecto guardar(Context c, Trayecto t) {
        if (t.distancia < MINIMO) return null;
        JSONArray a = new JSONArray();
        try {
            a.put(t.json());
            for (Trayecto x : leer(c)) { if (a.length() >= MAXIMO) break; a.put(x.json()); }
        } catch (JSONException e) { return null; }
        memoria(c).edit().putString(CLAVE, a.toString()).apply();
        return t;
    }

    static synchronized List<Trayecto> leer(Context c) {
        List<Trayecto> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(memoria(c).getString(CLAVE, "[]"));
            for (int i = 0; i < a.length(); i++) l.add(Trayecto.de(a.getJSONObject(i)));
        } catch (JSONException e) { /* lista dañada: se empieza de nuevo */ }
        return l;
    }

    static synchronized void borrar(Context c) { memoria(c).edit().remove(CLAVE).apply(); }
}
