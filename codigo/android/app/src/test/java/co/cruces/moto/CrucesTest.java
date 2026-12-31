package co.cruces.moto;

import static org.junit.Assert.*;
import org.json.JSONObject;
import org.junit.Test;

public class CrucesTest {
    private static String shape(double[][] p) {
        StringBuilder s = new StringBuilder(); long a = 0, b = 0;
        for (double[] q : p) { long x = Math.round(q[0] * 1e6), y = Math.round(q[1] * 1e6); cod(s, x - a); cod(s, y - b); a = x; b = y; }
        return s.toString();
    }
    private static void cod(StringBuilder s, long v) { v = v < 0 ? ~(v << 1) : v << 1; while (v >= 32) { s.append((char) ((32 | (v & 31)) + 63)); v >>= 5; } s.append((char) (v + 63)); }
    /** 1 km al norte, giro a la derecha y 1 km al oriente. */
    private static Ruta ele() throws Exception {
        String f = shape(new double[][]{{4.6, -74.1}, {4.609, -74.1}, {4.609, -74.091}}).replace("\\", "\\\\");
        return new Ruta("{\"trip\":{\"summary\":{\"time\":200},\"legs\":[{\"shape\":\"" + f + "\",\"maneuvers\":[{\"type\":1,\"begin_shape_index\":0,\"end_shape_index\":1},"
                + "{\"type\":10,\"begin_shape_index\":1,\"end_shape_index\":2,\"street_names\":[\"Avenida Calle 63\"]},{\"type\":4,\"begin_shape_index\":2,\"end_shape_index\":2}]}]}}");
    }
    @Test public void seguirGirarPerderseYLlegar() throws Exception {
        Ruta r = ele(); assertEquals(1994, r.largo, 10); assertEquals("Av. Cl. 63", r.maniobras.get(0).calle);
        Motor m = new Motor(); m.poner(r, new Vias()); assertTrue(m.posicion(-1, 0).contains("gps"));
        m.mover(4.6018, -74.1, 10, 5, 1000); JSONObject p = new JSONObject(m.posicion(-1, 1000));
        assertEquals("Gira a la derecha", p.getString("t")); assertEquals("giro_der", p.getString("f")); assertEquals(1, p.getInt("n")); assertEquals(0, p.getInt("av"));
        int v = new JSONObject(m.mapa(1000)).getInt("id"); p = new JSONObject(m.posicion(v, 1000));
        assertEquals(240, p.getInt("x"), 2); assertEquals(340, p.getInt("y"), 2); assertEquals(0, p.getInt("n"));
        m.mover(4.6087, -74.1, 10, 5, 2000); p = new JSONObject(m.posicion(v, 2000)); assertEquals(1, p.getInt("av")); assertEquals("cerca del giro pide vista nueva", 1, p.getInt("n"));
        m.mover(4.609, -74.0985, 10, 5, 3000); assertEquals("Tu destino", new JSONObject(m.posicion(v, 3000)).getString("t"));
        for (int i = 0; i < 4; i++) m.mover(4.606, -74.0985, 10, 5, 4000 + i * 1000);
        assertTrue(m.perdido()); assertEquals("fuera", new JSONObject(m.posicion(v, 8000)).getString("e"));
        m.mover(4.609, -74.0911, 10, 5, 9000); m.mover(4.609, -74.0911, 10, 5, 10000); assertTrue(m.llego());
    }
    @Test public void ajustesParaElReloj() throws Exception {
        JSONObject o = new JSONObject(Ajustes.agregar("{\"e\":\"sin_ruta\"}", 30, Tema.VICE, 70, Musica.json(true, "Canción \"A\"", "x".repeat(90), 40)));
        assertEquals(70, o.getInt("b")); JSONObject m = o.getJSONObject("mu"); assertEquals("Canción \"A\"", m.getString("t")); assertEquals(60, m.getString("a").length()); assertEquals(1, m.getInt("p")); assertEquals(40, m.getInt("v"));
        assertFalse(new JSONObject(Ajustes.agregar("{\"e\":\"sin_ruta\"}", 0, Tema.CLASICO, -1, null)).has("mu"));
        assertEquals("sin_ruta", o.getString("e")); assertEquals(30, o.getInt("s")); assertEquals("vice", o.getString("m"));
        assertSame(Tema.CLASICO, Tema.de("")); assertSame(Tema.VICE, Tema.de("vice")); assertSame(Tema.CLASICO, Tema.de("otro"));
        assertEquals("15 segundos", Ajustes.nombre(15)); assertEquals("1 minuto", Ajustes.nombre(60)); assertEquals("5 minutos", Ajustes.nombre(300)); assertEquals("Siempre encendida", Ajustes.nombre(0));
    }
    @Test public void compartidoDesdeMaps() {
        Compartido c = Compartido.leer("Parque Simón Bolívar\nhttps://maps.app.goo.gl/abc"); assertEquals("Parque Simón Bolívar", c.nombre); assertFalse(c.ubicado());
        c = Compartido.leer("https://www.google.com/maps/place/Plaza+de+Bol%C3%ADvar/@4.59,-74.07,17z/data=!3m1!4b1!4m6!3m5!8m2!3d4.5981!4d-74.0760"); assertEquals(4.5981, c.lat, 1e-9); assertEquals(-74.076, c.lon, 1e-9); assertEquals("Plaza de Bolívar", c.nombre);
        c = Compartido.leer("https://maps.google.com/?q=4.65,-74.1"); assertEquals(4.65, c.lat, 1e-9);
        c = Compartido.leer("geo:0.0,0.0?q=Calle 63"); assertFalse(c.ubicado()); assertEquals("Calle 63", c.nombre);
        assertFalse(Compartido.deGoogle("https://google.com.sitio.co/x")); assertFalse(Compartido.deGoogle("http://goo.gl/x"));
    }
    @Test public void direccionHastaLaComa() {
        Compartido c = Compartido.leer("Cra. 7 # 40-62, Chapinero, Bogotá, DC, BOGOTA, DC\nhttps://maps.app.goo.gl/abc");
        assertEquals("Cra. 7 # 40-62", c.nombre); assertTrue(c.completa.endsWith("BOGOTA, DC"));
        c = Compartido.leer("https://maps.google.com/?q=Cl.+16+%23+5A-41,+La+Candelaria,+Bogot%C3%A1"); assertEquals("Cl. 16 # 5A-41", c.nombre);
        assertEquals("5A-41", Direccion.placa(c.nombre)); assertEquals("40-62", Direccion.placa("carrera 7 no. 40 - 62")); assertEquals("", Direccion.placa("Unicentro"));
        assertTrue(Direccion.tienePlaca("Calle 16 5a-41", "5A-41")); assertFalse(Direccion.tienePlaca("Calle 16 15A-41", "5A-41"));
    }
    @Test public void servidorLocal() throws Exception {
        Servidor s = new Servidor(new Servidor.Fuente() {
            public String posicion(java.util.Map<String, String> m) { return "pos" + m.get("v"); }
            public String mapa(java.util.Map<String, String> m) { return "mapa ª" + (m.containsKey("reloj") ? m.get("reloj") : ""); }
            public String terminar(java.util.Map<String, String> m) { return "fin" + m.get("k"); }
            public String musica(java.util.Map<String, String> m) { return "mus" + m.get("a"); }
        }, 0);
        try {
            String u = "http://127.0.0.1:" + s.puerto();
            assertEquals("musplay", new String(Red.pedir(u + "/musica?a=play", null), "UTF-8"));
            assertEquals("pos7", new String(Red.pedir(u + "/pos?v=7", null), "UTF-8")); assertEquals("finab", new String(Red.pedir(u + "/terminar?k=ab", null), "UTF-8")); assertEquals("mapa ª", new String(Red.pedir(u + "/mapa", null), "UTF-8")); assertEquals("mapa ªbip5", new String(Red.pedir(u + "/mapa?reloj=bip5", null), "UTF-8"));
        } finally { s.cerrar(); }
    }

    /** Lat 4.6: 0.0001 grados de latitud son unos 11 m. */
    @Test public void velocidadPromedioYMaxima() {
        Velocidad v = new Velocidad(); double lat = 4.6; long t = 0;
        // 60 s a 36 km/h (10 m/s)
        for (int i = 0; i <= 60; i++, t += 1000, lat += 10 / 111_195.0) v.agregar(lat, -74.1, 10, 5, t);
        // Un salto del GPS de 1 km en un segundo no cuenta
        v.agregar(lat + 0.009, -74.1, -1, 5, t); t += 1000;
        // Una sola lectura de 150 km/h, aislada, tampoco infla la maxima
        lat += 10 / 111_195.0; v.agregar(lat, -74.1, 41.7, 5, t); t += 1000;
        // 30 s detenido en un semaforo, con el GPS moviendose un poco
        for (int i = 0; i < 30; i++, t += 1000) v.agregar(lat + (i % 2) * 0.00001, -74.1, 0.3, 8, t);
        // 20 s a 72 km/h
        for (int i = 0; i < 20; i++, t += 1000) { lat += 20 / 111_195.0; v.agregar(lat, -74.1, 20, 5, t); }
        assertEquals(72, v.maxima() * 3.6, 0.5);
        assertEquals("el semaforo no baja el promedio", (600 + 10 + 400) / 82.0 * 3.6, v.promedio() * 3.6, 1.5);
        assertEquals(1010, v.distancia(), 15);
        assertEquals(t / 1000.0 - 1, v.duracion(), 1.5);
        assertEquals("72\u00A0km/h", Velocidad.kmh(20));
        // Lecturas imprecisas no cuentan
        Velocidad w = new Velocidad(); for (int i = 0; i < 10; i++) w.agregar(4.6 + i * 0.0003, -74.1, 33, 80, i * 1000);
        assertEquals(0, w.maxima(), 0); assertEquals(0, w.distancia(), 0);
    }
}
