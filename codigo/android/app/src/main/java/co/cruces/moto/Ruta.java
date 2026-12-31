package co.cruces.moto;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Ruta calculada por Valhalla, en metros. */
final class Ruta {
    static final class Maniobra {
        int tipo; String titulo, calle, voz, flecha, via = "";   // voz y via: para decir en voz alta
        double entrada, punto;   // metros desde el inicio: donde empieza el cruce y donde hay que salir
    }
    final Geo geo; final double[] x, y, d;   // d: metros acumulados
    final List<Maniobra> maniobras = new ArrayList<>();
    final double largo, segundos;
    final String calles;   // las vias principales, en el orden en que se recorren

    Ruta(String json) throws JSONException {
        JSONObject viaje = new JSONObject(json).getJSONObject("trip"), tramo = viaje.getJSONArray("legs").getJSONObject(0);
        double[] ll = decodificar(tramo.getString("shape"));
        int n = ll.length / 2;
        geo = new Geo(ll[0], ll[1]); x = new double[n]; y = new double[n]; d = new double[n];
        for (int i = 0; i < n; i++) {
            x[i] = geo.x(ll[2 * i + 1]); y[i] = geo.y(ll[2 * i]);
            if (i > 0) d[i] = d[i - 1] + Math.hypot(x[i] - x[i - 1], y[i] - y[i - 1]);
        }
        largo = d[n - 1]; segundos = viaje.getJSONObject("summary").getDouble("time");
        JSONArray ms = tramo.getJSONArray("maneuvers");
        for (int i = 0; i < ms.length(); i++) {
            JSONObject m = ms.getJSONObject(i); int tipo = m.getInt("type");
            if (tipo < 4 || tipo == 7 || tipo == 8 || tipo == 27) continue;   // inicio, continuar y fin de rotonda
            Maniobra o = new Maniobra(); o.tipo = tipo;
            o.entrada = o.punto = d[m.getInt("begin_shape_index")];
            JSONObject nombres = m;
            if (tipo == 26) {
                o.punto = d[m.getInt("end_shape_index")];
                if (i + 1 < ms.length() && ms.getJSONObject(i + 1).getInt("type") == 27) nombres = ms.getJSONObject(i + 1);
            }
            JSONArray c = nombres.optJSONArray("begin_street_names");
            if (c == null) c = nombres.optJSONArray("street_names");
            o.via = c == null ? "" : c.getString(0); o.calle = corta(o.via);
            o.titulo = titulo(tipo, m.optInt("roundabout_exit_count", 0)); o.voz = voz(tipo, m.optInt("roundabout_exit_count", 0)); o.flecha = flecha(o);
            maniobras.add(o);
        }
        java.util.Map<String, Double> porCalle = new java.util.LinkedHashMap<>();
        for (int i = 0; i < ms.length(); i++) {
            JSONArray c = ms.getJSONObject(i).optJSONArray("street_names");
            if (c != null) porCalle.merge(corta(c.getString(0)), ms.getJSONObject(i).optDouble("length", 0), Double::sum);
        }
        List<String> mayores = new ArrayList<>(porCalle.keySet());
        mayores.sort((p, q) -> Double.compare(porCalle.get(q), porCalle.get(p)));
        List<String> orden = new ArrayList<>(porCalle.keySet()); orden.retainAll(mayores.subList(0, Math.min(3, mayores.size())));
        calles = String.join(", ", orden);
        if (maniobras.isEmpty() || maniobras.get(maniobras.size() - 1).tipo > 6) {
            Maniobra o = new Maniobra(); o.tipo = 4; o.titulo = titulo(4, 0); o.voz = voz(4, 0); o.flecha = "destino"; o.calle = ""; o.entrada = o.punto = largo;
            maniobras.add(o);
        }
    }

    /** "34 min" o "1 h 5 min". */
    static String duracion(double segundos) {
        long m = Math.max(1, Math.round(segundos / 60)); return m < 60 ? m + " min" : m / 60 + " h" + (m % 60 > 0 ? " " + m % 60 + " min" : "");
    }
    static String distancia(double m) {
        return m < 1000 ? Motor.redondo(m) + " m" : String.format(java.util.Locale.ROOT, "%.1f", m / 1000).replace('.', ',') + " km";
    }

    static String corta(String s) {
        return s.replace("Avenida Carrera", "Av. Cra.").replace("Avenida Calle", "Av. Cl.").replace("Carrera", "Cra.").replace("Calle", "Cl.")
                .replace("Avenida", "Av.").replace("Diagonal", "Dg.").replace("Transversal", "Tv.").replace("Autopista", "Auto.");
    }

    private static String titulo(int t, int salida) {
        switch (t) {
            case 4: case 5: case 6: return "Tu destino";
            case 9: return "Sigue a la derecha";
            case 10: return "Gira a la derecha";
            case 11: return "Giro cerrado der.";
            case 12: case 13: return "Haz el retorno";
            case 14: return "Giro cerrado izq.";
            case 15: return "Gira a la izquierda";
            case 16: return "Sigue a la izquierda";
            case 17: return "Toma la rampa";
            case 18: return "Rampa derecha";
            case 19: return "Rampa izquierda";
            case 20: return "Salida derecha";
            case 21: return "Salida izquierda";
            case 22: return "Sigue derecho";
            case 23: return "Mantén la derecha";
            case 24: return "Mantén la izquierda";
            case 25: case 37: case 38: return "Incorpórate";
            case 26: return salida > 0 ? salida + "ª salida" : "Toma la rotonda";
            default: return "Sigue la ruta";
        }
    }

    /** Nombre de la imagen que muestra el reloj junto a la indicacion. */
    private String flecha(Maniobra m) {
        switch (m.tipo) {
            case 4: case 5: case 6: return "destino";
            case 9: case 18: case 20: case 23: return "suave_der";
            case 16: case 19: case 21: case 24: return "suave_izq";
            case 10: return "giro_der";
            case 15: return "giro_izq";
            case 11: return "cerrado_der";
            case 14: return "cerrado_izq";
            case 12: case 13: return "retorno";
            case 26: {   // giro real entre la via por la que llegas y la de salida, en pasos de 45 grados
                double[] a = en(m.entrada - 40), b = en(m.entrada - 8), c = en(m.punto + 8), e = en(m.punto + 45);
                double g = Math.toDegrees(Math.atan2(e[0] - c[0], e[1] - c[1]) - Math.atan2(b[0] - a[0], b[1] - a[1]));
                return "rotonda" + Math.floorMod(Math.round(g / 45), 8);
            }
            default: return "recto";
        }
    }

    private static final String[] ORDINAL = {"", "primera", "segunda", "tercera", "cuarta", "quinta", "sexta", "séptima", "octava", "novena", "décima"};

    private static String voz(int t, int salida) {
        switch (t) {
            case 4: case 5: case 6: return "llegas a tu destino";
            case 9: return "sigue a la derecha";
            case 10: return "gira a la derecha";
            case 11: return "haz un giro cerrado a la derecha";
            case 12: case 13: return "haz el retorno";
            case 14: return "haz un giro cerrado a la izquierda";
            case 15: return "gira a la izquierda";
            case 16: return "sigue a la izquierda";
            case 17: return "toma la rampa";
            case 18: return "toma la rampa de la derecha";
            case 19: return "toma la rampa de la izquierda";
            case 20: return "toma la salida de la derecha";
            case 21: return "toma la salida de la izquierda";
            case 22: return "sigue derecho";
            case 23: return "mantente a la derecha";
            case 24: return "mantente a la izquierda";
            case 25: case 37: case 38: return "incorpórate";
            case 26: return salida > 0 && salida < ORDINAL.length ? "toma la " + ORDINAL[salida] + " salida" : "toma la rotonda";
            default: return "sigue la ruta";
        }
    }

    private static double[] decodificar(String s) {
        List<Double> r = new ArrayList<>(); long[] v = {0, 0};
        for (int i = 0, c = 0; i < s.length(); c ^= 1) {
            long n = 0; int b, sh = 0;
            do { b = s.charAt(i++) - 63; n |= (long) (b & 31) << sh; sh += 5; } while (b >= 32);
            v[c] += (n & 1) != 0 ? ~(n >> 1) : n >> 1; r.add(v[c] / 1e6);
        }
        double[] a = new double[r.size()];
        for (int i = 0; i < a.length; i++) a[i] = r.get(i);
        return a;
    }

    /** Punto a m metros del inicio. */
    double[] en(double m) {
        int u = d.length - 1;
        if (m <= 0) return new double[]{x[0], y[0]};
        if (m >= d[u]) return new double[]{x[u], y[u]};
        int i = java.util.Arrays.binarySearch(d, m); if (i < 0) i = -i - 1;
        double s = d[i] - d[i - 1], t = s == 0 ? 0 : (m - d[i - 1]) / s;
        return new double[]{x[i - 1] + (x[i] - x[i - 1]) * t, y[i - 1] + (y[i] - y[i - 1]) * t};
    }
}
