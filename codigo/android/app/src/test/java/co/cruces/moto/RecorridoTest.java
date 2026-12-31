package co.cruces.moto;

import static org.junit.Assert.*;
import java.io.File;
import java.io.PrintWriter;
import java.util.Random;
import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;

/** Recorre rutas reales de Bogota con GPS ruidoso. Usa internet: corre solo con CRUCES_SALIDA=carpeta. */
public class RecorridoTest {
    private static final double[][] RUTAS = {
        {4.5978, -74.1149, 310, 4.6584, -74.0937},     // Cl. 26 Sur a Simon Bolivar, varias glorietas
        {4.6097, -74.0817, -1, 4.6768, -74.0483},      // Centro a Parque de la 93
        {4.7016, -74.1469, -1, 4.6097, -74.0700},      // Aeropuerto a Centro
    };
    @Test public void recorrer() throws Exception {
        String dir = System.getenv("CRUCES_SALIDA"); Assume.assumeTrue(dir != null);
        File cache = new File(dir, "cache"); cache.mkdirs(); Red red = new Red(cache); Random azar = new Random(1);
        for (int k = 0; k < RUTAS.length; k++) {
            double[] q = RUTAS[k]; long t0 = System.nanoTime();
            Ruta r = red.ruta(q[0], q[1], q[2], q[3], q[4]); Vias v = red.vias(r);
            System.out.printf("RUTA %d: %.1f km, %d maniobras, %d vias, %d ms%n", k, r.largo / 1000, r.maniobras.size(), v.todas.size(), (System.nanoTime() - t0) / 1000000);
            for (Ruta.Maniobra m : r.maniobras) System.out.printf("   %6.0f m  %-22s %-12s %s%n", m.punto, m.titulo, m.flecha, m.calle);
            Motor mo = new Motor(); mo.poner(r, v); double vel = 40 / 3.6, error = 0, peor = 0; int id = -1, mapas = 0, bytes = 0, ult = 0, maxb = 0; long prox = 0; double ms = 0;
            try (PrintWriter w = new PrintWriter(new File(dir, "r" + k + ".jsonl"), "UTF-8"); PrintWriter bip = new PrintWriter(new File(dir, "bip" + k + ".jsonl"), "UTF-8")) {
                for (long s = 0; s * vel < r.largo && !mo.llego(); s++) {
                    double[] p = r.en(s * vel); double x = p[0] + azar.nextGaussian() * 5, y = p[1] + azar.nextGaussian() * 5;
                    mo.mover(r.geo.lat(y), r.geo.lon(x), vel, 5, s * 1000);
                    error = Math.max(error, Math.abs(mo.avance() - s * vel));
                    String voz = mo.hablar();
                    if (voz != null) { int f = 0; while (f < r.maniobras.size() - 1 && r.maniobras.get(f).punto < mo.avance() - 12) f++;
                        System.out.printf("   VOZ %5d s, faltan %4.0f m: %s%n", s, r.maniobras.get(f).punto - mo.avance(), voz); }
                    assertFalse("perdido en " + s * vel, mo.perdido());
                    String pos = mo.posicion(id, s * 1000 + 200); JSONObject o = new JSONObject(pos);
                    if (s * 1000 >= prox || o.getInt("n") == 1) {
                        long a = System.nanoTime(); String mapa = mo.mapa(s * 1000 + 200); ms = Math.max(ms, (System.nanoTime() - a) / 1e6);
                        id = new JSONObject(mapa).getInt("id"); mapas++; bytes += mapa.length(); maxb = Math.max(maxb, mapa.length()); prox = s * 1000 + 5000;
                        pos = mo.posicion(id, s * 1000 + 200); o = new JSONObject(pos); assertEquals(0, o.getInt("n"));
                        String chico = mo.mapa(s * 1000 + 200, Pantalla.BIP5); JSONObject cp = new JSONObject(mo.posicion(new JSONObject(chico).getInt("id"), s * 1000 + 200));
                        assertTrue("punto fuera del Bip 5 " + cp, cp.getInt("x") > 10 && cp.getInt("x") < 310 && cp.getInt("y") > 80 && cp.getInt("y") < 318); bip.println("{\"mapa\":" + chico + ",\"pos\":" + cp + "}");
                        w.println("{\"s\":" + s + ",\"mapa\":" + mapa + ",\"pos\":" + pos + "}");
                    } else w.println("{\"s\":" + s + ",\"pos\":" + pos + "}");
                    int X = o.getInt("x"), Y = o.getInt("y");
                    assertTrue("punto fuera de pantalla " + pos, Math.hypot(X - 240, Y - 240) < 225 && Y > 90);
                    if (o.getInt("av") != ult) { ult = o.getInt("av"); }
                }
            }
            System.out.printf("   mapas %d, media %d B, max %d B, calculo max %.0f ms, error de avance max %.0f m, avisos %d de %d%n", mapas, bytes / mapas, maxb, ms, error, ult, r.maniobras.size());
        }
    }
}
