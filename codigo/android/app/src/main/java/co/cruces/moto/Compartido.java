package co.cruces.moto;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Entiende lo que llega desde el boton Compartir de Google Maps o un enlace geo:. */
final class Compartido {
    private static final String N = "(-?\\d{1,3}\\.\\d+)";
    private static final Pattern URL_ = Pattern.compile("https://\\S+"), PIN = Pattern.compile("!3d" + N + "!4d" + N),
            PARAMETRO = Pattern.compile("[?&](?:q|query|ll|destination|daddr)=(?:loc:)?" + N + ",\\s*" + N), ARROBA = Pattern.compile("@" + N + "," + N),
            BUSQUEDA = Pattern.compile("/search/" + N + ",\\s*" + N), GEO = Pattern.compile("^geo:" + N + "," + N),
            LUGAR = Pattern.compile("/place/([^/@?]+)"), TEXTO_Q = Pattern.compile("[?&]q=([^&]+)");

    String nombre = "", completa = ""; double lat = Double.NaN, lon = Double.NaN;

    boolean ubicado() { return !Double.isNaN(lat); }

    /** Sin internet: solo mira el texto. */
    static Compartido leer(String texto) {
        Compartido c = new Compartido(); String t = texto.trim();
        Matcher u = URL_.matcher(t); String enlace = u.find() ? u.group() : t.startsWith("geo:") ? t : "";
        String antes = (enlace.isEmpty() ? t : t.substring(0, t.indexOf(enlace))).trim();
        if (!antes.isEmpty()) c.nombrar(antes.split("\\R")[0]);
        c.mirar(enlace);
        return c;
    }

    /** Sigue los enlaces cortos de Google Maps hasta encontrar las coordenadas. */
    static Compartido resolver(String texto) throws IOException {
        Compartido c = leer(texto); Matcher m = URL_.matcher(texto);
        String u = m.find() ? m.group() : null;
        for (int i = 0; i < 6 && u != null && !c.ubicado() && deGoogle(u); i++) {
            HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
            h.setInstanceFollowRedirects(false); h.setConnectTimeout(10_000); h.setReadTimeout(10_000);
            try { String s = h.getHeaderField("Location"); u = s == null ? null : new URL(new URL(u), s).toString(); } finally { h.disconnect(); }
            if (u != null) { c.mirar(u); if (!c.ubicado()) c.mirar(decodificar(u)); }
        }
        return c;
    }

    static boolean deGoogle(String u) {
        try {
            URL x = new URL(u); String h = x.getHost();
            return x.getProtocol().equals("https") && (h.equals("goo.gl") || h.endsWith(".goo.gl") || h.equals("google.com") || h.endsWith(".google.com") || h.endsWith(".google.com.co"));
        } catch (IOException e) { return false; }
    }

    private void mirar(String u) {
        if (u.isEmpty()) return;
        for (Pattern p : new Pattern[]{PIN, PARAMETRO, BUSQUEDA, GEO, ARROBA}) {
            Matcher m = p.matcher(u);
            if (m.find()) {
                double a = Double.parseDouble(m.group(1)), o = Double.parseDouble(m.group(2));
                if (Math.abs(a) <= 90 && Math.abs(o) <= 180 && (a != 0 || o != 0)) { lat = a; lon = o; break; }
            }
        }
        if (nombre.isEmpty()) for (Pattern p : new Pattern[]{LUGAR, TEXTO_Q}) {
            Matcher m = p.matcher(u);
            if (m.find() && !decodificar(m.group(1)).matches("[-\\d., ]+")) { nombrar(decodificar(m.group(1))); break; }
        }
    }

    /** Al buscador solo llega la direccion hasta la primera coma; la completa sirve para ubicarla en su ciudad. */
    private void nombrar(String s) { completa = s.trim(); nombre = Direccion.hastaComa(completa); }

    private static String decodificar(String s) {
        try { return URLDecoder.decode(s, "UTF-8"); } catch (IOException | IllegalArgumentException e) { return s; }
    }
}
