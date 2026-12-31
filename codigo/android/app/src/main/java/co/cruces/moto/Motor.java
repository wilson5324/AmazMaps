package co.cruces.moto;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Sigue tu avance por la ruta y prepara lo que muestra el reloj. No depende de Android. */
final class Motor {
    private static final double CERCA = 160;            // desde aqui la vista se centra en el cruce
    private static final double[] METROS = {5, 7, 9, 10, 11};
    private static final int[] MIN = {4, 6, 8, 9, 10}, MAX = {9, 13, 15, 17, 18};

    private static final class Vista { double fx, fy, sx, sy, cos, sin, esc; String clave; Pantalla t; }
    private static final class Trazo { Vias.Via via; List<double[]> p; double cerca; }

    private Ruta ruta; private Vias vias = new Vias();
    private double avance, gx, gy, vel, separacion; private long hora = -1;
    private int fuera, siguiente; private boolean llego; private int version, avisos; private Ruta.Maniobra avisada, anunciada, ordenada; private boolean despedida;
    private final Map<Integer, Vista> vistas = new LinkedHashMap<Integer, Vista>() {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer, Vista> e) { return size() > 12; }
    };

    synchronized void poner(Ruta r, Vias v) {
        ruta = r; vias = v; avance = 0; fuera = 0; siguiente = 0; llego = false; avisada = anunciada = ordenada = null; despedida = false; hora = -1;
    }
    synchronized boolean perdido() { return ruta != null && !llego && fuera >= 4; }
    synchronized boolean llego() { return llego; }
    synchronized double avance() { return avance; }
    /** Donde vas ahora: latitud, longitud y rumbo en grados; o null sin posicion. */
    synchronized double[] donde(long ahora) {
        if (ruta == null || hora < 0) return null;
        double est = estimado(ahora); double[] p = fuera >= 2 ? new double[]{gx, gy} : ruta.en(est), a = ruta.en(est - 5), b = ruta.en(est + 20);
        return new double[]{ruta.geo.lat(p[1]), ruta.geo.lon(p[0]), (Math.toDegrees(Math.atan2(b[0] - a[0], b[1] - a[1])) + 360) % 360};
    }
    synchronized double separacion() { return separacion; }

    /** Nueva posicion del GPS. velocidad en m/s, ahora en ms. */
    synchronized void mover(double lat, double lon, double velocidad, double precision, long ahora) {
        if (ruta == null) return;
        gx = ruta.geo.x(lon); gy = ruta.geo.y(lat); vel = velocidad;
        boolean primera = hora < 0; hora = ahora;
        double limite = Math.max(35, Math.min(80, precision * 1.5));
        double[] m = primera ? cercano(0, ruta.largo) : cercano(avance - 60, avance + 350);
        if (m[1] > limite && !primera) { double[] t = cercano(0, ruta.largo); if (t[1] < limite && t[0] > avance) m = t; }
        separacion = m[1];
        if (m[1] > limite) { fuera++; return; }
        fuera = 0; avance = m[0];
        while (siguiente < ruta.maniobras.size() - 1 && avance > ruta.maniobras.get(siguiente).punto + 12) siguiente++;
        if (ruta.largo - avance < 25) llego = true;
        Ruta.Maniobra s = ruta.maniobras.get(siguiente);
        // El aviso sale unos segundos antes: 40 m a baja velocidad, mas si vas rapido
        if (s != avisada && s.punto - avance < Math.max(40, vel * 3.5)) { avisada = s; avisos++; }
    }

    /** Frase que toca decir ahora, o null. Se llama despues de cada posicion. */
    synchronized String hablar() {
        if (ruta == null || hora < 0 || fuera > 0) return null;
        if (llego) { if (despedida) return null; despedida = true; return "Llegaste a tu destino"; }
        Ruta.Maniobra s = ruta.maniobras.get(siguiente);
        boolean rotonda = s.tipo == 26, destino = s.tipo <= 6;
        double entrada = s.entrada - avance, salida = s.punto - avance;
        // En una rotonda se dice mas cerca, para no confundirla con la salida anterior
        double umbral = rotonda ? Math.max(25, vel * 2.5) : Math.max(40, vel * 3.5);
        if (salida < umbral) {
            if (ordenada == s) return null;
            ordenada = s;
            if (destino) return null;
            return rotonda && anunciada == s ? "Sal ahora" : mayuscula(s.voz) + (rotonda ? "" : " ahora");
        }
        // Primer aviso a unos 300 m, solo si alcanza a decirse antes de la orden
        if (anunciada == s || entrada > Math.max(300, vel * 18) || salida < umbral + vel * 4) return null;
        anunciada = s;
        long m = Math.round(entrada / 50) * 50;
        StringBuilder o = new StringBuilder(m > 0 ? "En " + m + " metros" + (destino ? " " : ", ") : "");
        if (rotonda) o.append("en la rotonda, ");
        o.append(s.voz);
        if (!destino && !s.via.isEmpty()) o.append(" hacia ").append(s.via.matches("(Avenida|Calle|Carrera|Diagonal|Transversal|Autopista|Vía) .*") ? "la " : "").append(s.via);
        if (siguiente + 1 < ruta.maniobras.size()) {
            Ruta.Maniobra n = ruta.maniobras.get(siguiente + 1);
            if (n.entrada - s.punto < 120) o.append(", y luego ").append(n.voz);
        }
        return mayuscula(o.toString());
    }
    private static String mayuscula(String s) { return Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    private double[] cercano(double desde, double hasta) {
        double mejor = 1e18, donde = avance;
        for (int i = 1; i < ruta.x.length; i++) {
            if (ruta.d[i] < desde) continue;
            if (ruta.d[i - 1] > hasta) break;
            double ax = ruta.x[i - 1], ay = ruta.y[i - 1], bx = ruta.x[i] - ax, by = ruta.y[i] - ay, l2 = bx * bx + by * by;
            double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((gx - ax) * bx + (gy - ay) * by) / l2));
            double q = Math.hypot(ax + t * bx - gx, ay + t * by - gy);
            if (q < mejor) { mejor = q; donde = ruta.d[i - 1] + t * Math.sqrt(l2); }
        }
        return new double[]{donde, mejor};
    }

    /** Avance estimado ahora, compensando la edad del GPS y el viaje por Bluetooth. */
    private double estimado(long ahora) {
        return Math.min(ruta.largo, avance + vel * Math.min(2.5, (ahora - hora) / 1000.0 + 0.4));
    }

    private String clave() {
        return System.identityHashCode(ruta) + (ruta.maniobras.get(siguiente).punto - avance < CERCA ? "c" : "r") + siguiente + (fuera >= 2 ? "f" : "");
    }

    /** Respuesta de cada segundo. v: version del mapa que tiene el reloj, o -1. */
    synchronized String posicion(int v, long ahora) {
        if (ruta == null) return "{\"e\":\"sin_ruta\"}";
        if (hora < 0) return "{\"e\":\"gps\"}";
        long edad = Math.max(0, ahora - hora);
        String e = llego ? "llego" : fuera >= 2 ? "fuera" : edad > 4000 ? "gps_debil" : "ok";
        double est = estimado(ahora); Ruta.Maniobra s = ruta.maniobras.get(siguiente);
        StringBuilder o = new StringBuilder("{\"e\":\"").append(e).append('"');
        Vista w = vistas.get(v);
        if (w != null) {
            double[] p = fuera >= 2 ? new double[]{gx, gy} : ruta.en(est), q = pantalla(w, p[0], p[1]);
            o.append(",\"x\":").append(Math.round(q[0])).append(",\"y\":").append(Math.round(q[1]));
        }
        double falta = Math.max(0, ruta.largo - est);
        o.append(",\"d\":").append(redondo(Math.max(0, s.punto - est))).append(",\"t\":\"").append(s.titulo).append("\",\"f\":\"").append(s.flecha)
                .append("\",\"c\":\"").append(s.calle.replace("\\", "").replace("\"", "")).append('"');
        o.append(",\"pie\":\"").append(Math.max(1, Math.round(ruta.segundos * falta / Math.max(1, ruta.largo) / 60))).append(" min  ")
                .append(String.format(Locale.ROOT, "%.1f", falta / 1000).replace('.', ',')).append(" km\"");
        // n = 1: el mapa que tiene el reloj ya no corresponde y debe pedir otro
        return o.append(",\"av\":").append(avisos).append(",\"n\":").append(w == null || !w.clave.equals(clave()) ? 1 : 0).append('}').toString();
    }

    static long redondo(double m) { return m >= 1000 ? Math.round(m / 100) * 100 : Math.round(m / 10) * 10; }

    synchronized String mapa(long ahora) { return mapa(ahora, Pantalla.REDONDA); }
    /** Mapa nuevo: lineas en pixeles de la pantalla del reloj que lo pide. */
    synchronized String mapa(long ahora, Pantalla t) {
        if (ruta == null || hora < 0) return "{\"id\":-1}";
        double est = estimado(ahora); Ruta.Maniobra s = ruta.maniobras.get(siguiente);
        double[] p = fuera >= 2 ? new double[]{gx, gy} : ruta.en(est), a, b;
        Vista w = new Vista(); w.clave = clave(); w.t = t; w.sx = t.centro;
        if (s.punto - avance < CERCA) {
            double[] f = ruta.en((s.entrada + s.punto) / 2); w.fx = f[0]; w.fy = f[1]; w.sy = t.cruce;
            w.esc = Math.max(t.menor, Math.min(t.mayor, t.alcance / Math.max(1, Math.hypot(f[0] - p[0], f[1] - p[1]))));
            a = ruta.en(s.entrada - 55); b = ruta.en(s.entrada - 8);   // la via por la que llegas apunta hacia arriba
        } else {
            w.fx = p[0]; w.fy = p[1]; w.sy = t.yo; w.esc = t.marcha; a = ruta.en(est - 10); b = ruta.en(est + 70);
        }
        double l = Math.hypot(b[0] - a[0], b[1] - a[1]);
        if (l < 1) { a = ruta.en(est - 30); b = ruta.en(est + 30); l = Math.max(1, Math.hypot(b[0] - a[0], b[1] - a[1])); }
        w.cos = (b[1] - a[1]) / l; w.sin = (b[0] - a[0]) / l;
        vistas.put(++version, w);

        // El mapa trae tu posicion para que el punto cambie al mismo tiempo que el dibujo
        double[] yo = pantalla(w, p[0], p[1]);
        StringBuilder o = new StringBuilder("{\"id\":").append(version).append(",\"x\":").append(Math.round(yo[0]))
                .append(",\"y\":").append(Math.round(yo[1])).append(",\"vias\":[");
        calles(w, o);
        o.append("],\"ruta\":");
        List<double[]> r = new ArrayList<>(); boolean visto = false;
        for (double m = Math.max(0, est - 220 / w.esc); m <= Math.min(ruta.largo, est + 900); m += 3) {
            double[] q = ruta.en(m); q = pantalla(w, q[0], q[1]);
            // Lo recorrido puede salir de la pantalla; despues de tu posicion se corta en el primer borde
            if (!t.dentro(q[0], q[1])) { if (m > est && visto) break; if (m <= est) r.clear(); continue; }
            visto |= m > est; r.add(q);
        }
        r = simplificar(r, 0.8); lista(o, r); o.append(",\"punta\":[");
        if (r.size() > 1) {
            double[] q = r.get(r.size() - 1), u = r.get(r.size() - 2); double g = Math.atan2(q[1] - u[1], q[0] - u[0]);
            double[][] f = {{24, 0}, {22, 2.2}, {22, -2.2}};
            for (int i = 0; i < 3; i++) o.append(i == 0 ? "" : ",").append(Math.round(q[0] + f[i][0] * Math.cos(g + f[i][1])))
                    .append(',').append(Math.round(q[1] + f[i][0] * Math.sin(g + f[i][1])));
        }
        return o.append("]}").toString();
    }

    private void calles(Vista w, StringBuilder o) {
        double medio = (w.t.arriba + w.t.abajo) / 2.0, radio = (w.t.redonda ? 330 : 210) / w.esc, u = (w.t.centro - w.sx) / w.esc, t0 = (w.sy - medio) / w.esc;
        double cx = w.fx + u * w.cos + t0 * w.sin, cy = w.fy - u * w.sin + t0 * w.cos;
        List<Trazo> l = new ArrayList<>(); int puntos = 0;
        for (Vias.Via v : vias.todas) {
            if (v.x1 < cx - radio || v.x0 > cx + radio || v.y1 < cy - radio || v.y0 > cy + radio) continue;
            for (List<double[]> t : recortar(w, v.p)) {
                t = simplificar(t, v.rango == 0 ? 2 : 1); double largo = 0, cerca = 1e9;
                for (int i = 0; i < t.size(); i++) {
                    if (i > 0) largo += Math.hypot(t.get(i)[0] - t.get(i - 1)[0], t.get(i)[1] - t.get(i - 1)[1]);
                    cerca = Math.min(cerca, Math.hypot(t.get(i)[0] - w.t.centro, t.get(i)[1] - w.t.cruce));
                }
                if (largo < (v.rango == 0 ? 14 : 2)) continue;
                Trazo z = new Trazo(); z.via = v; z.p = t; z.cerca = cerca; l.add(z); puntos += t.size();
            }
        }
        // Si hay demasiado detalle, se quitan primero las calles menores mas alejadas del centro
        l.sort((p, q) -> p.via.rango != q.via.rango ? p.via.rango - q.via.rango : Double.compare(q.cerca, p.cerca));
        int desde = 0;
        while (puntos > w.t.puntos && desde < l.size() - 1) puntos -= l.get(desde++).p.size();
        boolean primero = true;
        for (int pasada = 0; pasada < 2; pasada++) for (Trazo z : l.subList(desde, l.size())) {
            Vias.Via v = z.via;
            if (v.puente != (pasada == 1)) continue;   // los puentes van encima
            int ancho = (int) Math.max(MIN[v.rango], Math.min(MAX[v.rango], Math.round(METROS[v.rango] * w.esc)));
            o.append(primero ? "" : ",").append('[').append(ancho).append(',').append((v.rango > 0 ? 1 : 0) + (v.puente ? 2 : 0));
            for (double[] q : z.p) o.append(',').append(Math.round(q[0])).append(',').append(Math.round(q[1]));
            o.append(']'); primero = false;
        }
    }

    private static double[] pantalla(Vista w, double x, double y) {
        double dx = x - w.fx, dy = y - w.fy;
        return new double[]{w.sx + (dx * w.cos - dy * w.sin) * w.esc, w.sy - (dx * w.sin + dy * w.cos) * w.esc};
    }

    private static List<List<double[]>> recortar(Vista w, double[] p) {
        List<List<double[]>> r = new ArrayList<>(); List<double[]> act = null; double[] a = pantalla(w, p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) {
            double[] b = pantalla(w, p[i], p[i + 1]); double t0 = 0, t1 = 1, dx = b[0] - a[0], dy = b[1] - a[1];
            double[] P = {-dx, dx, -dy, dy}, Q = {a[0] - 2, w.t.ancho - 2 - a[0], a[1] - w.t.arriba, w.t.abajo - a[1]}; boolean ok = true;
            for (int k = 0; k < 4 && ok; k++) {
                if (P[k] == 0) ok = Q[k] >= 0;
                else { double t = Q[k] / P[k]; if (P[k] < 0) t0 = Math.max(t0, t); else t1 = Math.min(t1, t); ok = t0 <= t1; }
            }
            if (!ok) act = null;
            else {
                if (act == null || t0 > 0) { act = new ArrayList<>(); r.add(act); act.add(new double[]{a[0] + t0 * dx, a[1] + t0 * dy}); }
                act.add(new double[]{a[0] + t1 * dx, a[1] + t1 * dy});
                if (t1 < 1) act = null;
            }
            a = b;
        }
        return r;
    }

    static List<double[]> simplificar(List<double[]> l, double e) {
        if (l.size() < 3) return l;
        double[] a = l.get(0), b = l.get(l.size() - 1); double n = Math.hypot(b[0] - a[0], b[1] - a[1]), peor = 0; int k = 0;
        for (int i = 1; i < l.size() - 1; i++) {
            double[] p = l.get(i);
            double q = n == 0 ? Math.hypot(p[0] - a[0], p[1] - a[1]) : Math.abs((b[0] - a[0]) * (a[1] - p[1]) - (a[0] - p[0]) * (b[1] - a[1])) / n;
            if (q > peor) { peor = q; k = i; }
        }
        List<double[]> r = new ArrayList<>();
        if (peor <= e) { r.add(a); r.add(b); return r; }
        r.addAll(simplificar(l.subList(0, k + 1), e)); r.remove(r.size() - 1);
        r.addAll(simplificar(l.subList(k, l.size()), e));
        return r;
    }

    private static void lista(StringBuilder o, List<double[]> l) {
        o.append('[');
        for (int i = 0; i < l.size(); i++) o.append(i == 0 ? "" : ",").append(Math.round(l.get(i)[0])).append(',').append(Math.round(l.get(i)[1]));
        o.append(']');
    }
}
