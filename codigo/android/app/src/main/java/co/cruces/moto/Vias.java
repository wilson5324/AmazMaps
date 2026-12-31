package co.cruces.moto;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Calles alrededor de la ruta, leidas de teselas vectoriales (formato MVT, esquema OpenMapTiles). */
final class Vias {
    static final int Z = 14;
    static final class Via {
        double[] p;              // x0,y0,x1,y1... en metros
        int rango;               // 0 calle menor ... 4 autopista
        boolean puente;
        double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9;
    }
    private static final Map<String, Integer> RANGOS = Map.of("motorway", 4, "trunk", 4, "primary", 3, "secondary", 2, "tertiary", 1, "minor", 0);
    final List<Via> todas = new ArrayList<>();

    static int tx(double lon) { return (int) Math.floor((lon + 180) / 360 * (1 << Z)); }
    static int ty(double lat) {
        double r = Math.toRadians(lat);
        return (int) Math.floor((1 - Math.log(Math.tan(r) + 1 / Math.cos(r)) / Math.PI) / 2 * (1 << Z));
    }

    void agregar(byte[] tesela, int tx, int ty, Geo geo) {
        Lector l = new Lector(tesela, 0, tesela.length);
        while (l.sigue()) { int c = l.campo(); if (c == 3 && l.tipo == 2) capa(l.sub(), tx, ty, geo); else l.saltar(); }
    }

    private void capa(Lector l, int tx, int ty, Geo geo) {
        String nombre = ""; int extension = 4096;
        List<Lector> elementos = new ArrayList<>(); List<String> claves = new ArrayList<>(), valores = new ArrayList<>();
        while (l.sigue()) switch (l.campo()) {
            case 1: nombre = l.texto(); break;
            case 2: elementos.add(l.sub()); break;
            case 3: claves.add(l.texto()); break;
            case 4: {
                Lector v = l.sub(); String s = "";
                while (v.sigue()) { int c = v.campo(); if (c == 1) s = v.texto(); else v.saltar(); }
                valores.add(s); break;
            }
            case 5: extension = (int) l.varint(); break;
            default: l.saltar();
        }
        if (!nombre.equals("transportation")) return;
        for (Lector e : elementos) elemento(e, claves, valores, extension, tx, ty, geo);
    }

    private void elemento(Lector e, List<String> claves, List<String> valores, int ext, int tx, int ty, Geo geo) {
        Lector etiquetas = null, forma = null; long tipo = 0;
        while (e.sigue()) switch (e.campo()) {
            case 2: etiquetas = e.sub(); break;
            case 3: tipo = e.varint(); break;
            case 4: forma = e.sub(); break;
            default: e.saltar();
        }
        if (tipo != 2 || etiquetas == null || forma == null) return;
        Integer rango = null; boolean puente = false;
        while (etiquetas.sigue()) {
            String k = claves.get((int) etiquetas.varint()), v = valores.get((int) etiquetas.varint());
            if (k.equals("class")) rango = RANGOS.get(v);
            else if (k.equals("brunnel")) puente = v.equals("bridge");
        }
        if (rango == null) return;
        int cx = 0, cy = 0; double[] buf = new double[64]; int n = 0;
        while (forma.sigue()) {
            int orden = (int) forma.varint(), veces = orden >> 3; orden &= 7;
            if (orden == 7) continue;
            for (int i = 0; i < veces; i++) {
                if (orden == 1 && n > 0) { cerrar(buf, n, rango, puente); n = 0; }
                cx += zz(forma.varint()); cy += zz(forma.varint());
                double tam = 1 << Z, lon = (tx + (double) cx / ext) / tam * 360 - 180;
                double lat = Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * (ty + (double) cy / ext) / tam))));
                if (n + 2 > buf.length) buf = Arrays.copyOf(buf, n * 2);
                buf[n++] = geo.x(lon); buf[n++] = geo.y(lat);
            }
        }
        cerrar(buf, n, rango, puente);
    }

    private void cerrar(double[] buf, int n, int rango, boolean puente) {
        if (n < 4) return;
        Via v = new Via(); v.p = Arrays.copyOf(buf, n); v.rango = rango; v.puente = puente;
        for (int i = 0; i < n; i += 2) {
            v.x0 = Math.min(v.x0, buf[i]); v.x1 = Math.max(v.x1, buf[i]); v.y0 = Math.min(v.y0, buf[i + 1]); v.y1 = Math.max(v.y1, buf[i + 1]);
        }
        todas.add(v);
    }

    private static int zz(long n) { return (int) ((n >>> 1) ^ -(n & 1)); }

    /** Lector minimo de protobuf. */
    private static final class Lector {
        final byte[] b; int i; final int fin; int tipo;
        Lector(byte[] b, int i, int fin) { this.b = b; this.i = i; this.fin = fin; }
        boolean sigue() { return i < fin; }
        long varint() { long r = 0; for (int s = 0; ; s += 7) { byte x = b[i++]; r |= (long) (x & 127) << s; if (x >= 0) return r; } }
        int campo() { int c = (int) varint(); tipo = c & 7; return c >> 3; }
        Lector sub() { int n = (int) varint(); Lector l = new Lector(b, i, i + n); i += n; return l; }
        String texto() { int n = (int) varint(); String s = new String(b, i, n, StandardCharsets.UTF_8); i += n; return s; }
        void saltar() { if (tipo == 0) varint(); else if (tipo == 1) i += 8; else if (tipo == 2) { int n = (int) varint(); i += n; } else i += 4; }
    }
}
