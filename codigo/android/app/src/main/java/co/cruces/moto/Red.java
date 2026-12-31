package co.cruces.moto;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Servicios publicos basados en OpenStreetMap: rutas (Valhalla), calles (OpenFreeMap) y busqueda (Photon). */
final class Red {
    private static final String AGENTE = "cruces-moto/0.1";
    private final File cache; private String plantilla;
    Red(File cache) { this.cache = cache; }

    static final class Lugar { String nombre, detalle; double lat, lon; }

    /** rumbo: hacia donde te mueves en grados, o -1 si estas quieto. */
    Ruta ruta(double lat, double lon, double rumbo, double lat2, double lon2) throws IOException, JSONException {
        JSONObject a = new JSONObject().put("lat", lat).put("lon", lon), b = new JSONObject().put("lat", lat2).put("lon", lon2);
        if (rumbo >= 0) a.put("heading", (int) rumbo % 360).put("heading_tolerance", 60);
        String q = new JSONObject().put("locations", new JSONArray().put(a).put(b)).put("costing", "motorcycle")
                .put("language", "es-ES").put("units", "kilometers").toString();
        return new Ruta(new String(pedir("https://valhalla1.openstreetmap.de/route", q), StandardCharsets.UTF_8));
    }

    /** Calles a menos de 400 m de la ruta. Las teselas quedan guardadas en el telefono. */
    Vias vias(Ruta r) throws IOException, JSONException {
        Set<Long> t = new LinkedHashSet<>();
        for (double m = 0; m <= r.largo + 200; m += 200) {
            double[] p = r.en(m);
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++)
                t.add((long) Vias.tx(r.geo.lon(p[0] + i * 400)) << 32 | Vias.ty(r.geo.lat(p[1] + j * 400)));
        }
        Vias v = new Vias();
        for (long k : t) { int x = (int) (k >> 32), y = (int) k; v.agregar(tesela(x, y), x, y, r.geo); }
        return v;
    }

    private byte[] tesela(int x, int y) throws IOException, JSONException {
        File f = new File(cache, "t14_" + x + "_" + y + ".pbf");
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 30L * 86400_000) return Files.readAllBytes(f.toPath());
        if (plantilla == null) plantilla = new JSONObject(new String(pedir("https://tiles.openfreemap.org/planet", null), StandardCharsets.UTF_8))
                .getJSONArray("tiles").getString(0);
        byte[] b = pedir(plantilla.replace("{z}", "14").replace("{x}", "" + x).replace("{y}", "" + y), null);
        File tmp = File.createTempFile("tesela", null, cache); Files.write(tmp.toPath(), b);
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
        return b;
    }

    List<Lugar> buscar(String texto, double lat, double lon) throws IOException, JSONException {
        String u = "https://photon.komoot.io/api/?limit=20&q=" + URLEncoder.encode(texto, "UTF-8");
        // Solo una zona aproximada (unos 10 km), para ordenar los resultados por cercania
        if (!Double.isNaN(lat)) u += String.format(Locale.ROOT, "&lat=%.1f&lon=%.1f", lat, lon);
        JSONArray a = new JSONObject(new String(pedir(u, null), StandardCharsets.UTF_8)).getJSONArray("features");
        List<Lugar> r = new ArrayList<>(); String placa = Direccion.placa(texto);
        for (int i = 0; i < a.length(); i++) {
            JSONObject p = a.getJSONObject(i).getJSONObject("properties");
            JSONArray c = a.getJSONObject(i).getJSONObject("geometry").getJSONArray("coordinates");
            Lugar l = new Lugar(); l.lon = c.getDouble(0); l.lat = c.getDouble(1);
            String calle = p.optString("street");
            if (!p.optString("housenumber").isEmpty()) calle += " " + p.optString("housenumber");
            l.nombre = p.optString("name").isEmpty() ? calle : p.optString("name");
            StringBuilder d = new StringBuilder();
            for (String s : new String[]{l.nombre.equals(calle) ? "" : calle, p.optString("district"), p.optString("city")})
                if (!s.isEmpty()) d.append(d.length() > 0 ? ", " : "").append(s);
            l.detalle = d.toString();
            boolean lejos = !Double.isNaN(lat) && Math.hypot(new Geo(lat, lon).x(l.lon), (l.lat - lat) * 110574) > 150_000;
            // Con una direccion, el servicio tambien devuelve calles parecidas con otro numero: no sirven
            if (!placa.isEmpty() && !Direccion.tienePlaca(calle + " " + l.nombre, placa)) continue;
            if (!l.nombre.isEmpty() && !lejos && r.size() < 8) r.add(l);
        }
        return r;
    }

    static byte[] pedir(String url, String cuerpo) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10_000); c.setReadTimeout(20_000);
        c.setRequestProperty("User-Agent", AGENTE); c.setRequestProperty("Accept-Encoding", "gzip");
        try {
            if (cuerpo != null) {
                c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream o = c.getOutputStream()) { o.write(cuerpo.getBytes(StandardCharsets.UTF_8)); }
            }
            if (c.getResponseCode() != 200) throw new IOException("El servicio respondió " + c.getResponseCode());
            try (InputStream i = "gzip".equals(c.getContentEncoding()) ? new GZIPInputStream(c.getInputStream()) : c.getInputStream()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n;
                while ((n = i.read(b)) > 0) o.write(b, 0, n);
                return o.toByteArray();
            }
        } finally { c.disconnect(); }
    }
}
