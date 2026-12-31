package co.cruces.moto;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Muestra en el telefono lo mismo que se ve en el reloj. */
final class MapaView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Tema t;
    private JSONObject mapa, pos; private int id = -1; private long proximo;

    MapaView(Context c, Tema t) { super(c); this.t = t; }

    /** Devuelve el estado en palabras. */
    String actualizar(ViajeService s, long ahora) {
        try {
            pos = new JSONObject(s.estado(id, ahora));
            if (pos.optInt("n") == 1 || (pos.has("d") && ahora >= proximo)) {
                mapa = new JSONObject(s.motor.mapa(ahora)); id = mapa.getInt("id"); proximo = ahora + 5000; pos = new JSONObject(s.estado(id, ahora));
            }
            invalidate();
            switch (pos.getString("e")) {
                case "gps": return "Buscando GPS, sal a cielo abierto";
                case "calculando": return "Calculando la ruta";
                case "sin_internet": return "Sin internet";
                case "llego": return "Llegaste";
                case "fuera": return "Fuera de la ruta, recalculando";
                default: return pos.getString("pie");
            }
        } catch (JSONException e) { return "Error: " + e.getMessage(); }
    }

    @Override protected void onDraw(Canvas c) {
        float k = Math.min(getWidth(), getHeight()) / 480f;
        c.translate((getWidth() - 480 * k) / 2, 0); c.scale(k, k);
        Path circulo = new Path(); circulo.addCircle(240, 240, 240, Path.Direction.CW); c.clipPath(circulo); c.drawColor(t.franja);
        if (mapa == null || pos == null || !pos.has("d")) return;
        try {
            p.setStyle(Paint.Style.FILL); p.setColor(t.fondo); c.drawRect(0, 108, 480, 381, p);
            JSONArray v = mapa.getJSONArray("vias");
            for (int i = 0; i < v.length(); i++) {
                JSONArray z = v.getJSONArray(i); int n = z.getInt(1);
                if ((n & 2) != 0) linea(c, z, 2, z.getInt(0) + 6, t.borde);
                linea(c, z, 2, z.getInt(0), (n & 1) != 0 ? t.via : t.calle);
            }
            JSONArray r = mapa.getJSONArray("ruta"), q = mapa.getJSONArray("punta");
            linea(c, r, 0, 19, t.borde); linea(c, r, 0, 13, t.ruta);
            p.setStyle(Paint.Style.FILL);
            if (q.length() == 6) {
                Path f = new Path(); f.moveTo(q.getInt(0), q.getInt(1)); f.lineTo(q.getInt(2), q.getInt(3)); f.lineTo(q.getInt(4), q.getInt(5)); f.close(); c.drawPath(f, p);
            }
            if (pos.has("x")) {
                p.setColor(Color.BLACK); c.drawCircle(pos.getInt("x"), pos.getInt("y"), 19, p);
                p.setColor(Color.WHITE); c.drawCircle(pos.getInt("x"), pos.getInt("y"), 15, p);
            }
            p.setColor(t.franja); c.drawRect(0, 0, 480, 108, p);
            p.setColor(t.linea); c.drawRect(0, 108, 480, 111, p);
            c.drawRect(0, 378, 480, 381, p); p.setColor(t.franja); c.drawRect(0, 381, 480, 480, p);
            p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.DEFAULT_BOLD);
            int d = pos.getInt("d");
            p.setColor(t.ruta); p.setTextSize(38); c.drawText(d < 1000 ? d + " m" : String.format("%.1f km", d / 1000.0), 240, 50, p);
            p.setColor(t.ruta); p.setTextSize(28); c.drawText(pos.getString("t"), 240, 92, p);
            p.setColor(Color.WHITE); p.setTextSize(22); String[] pie = pos.getString("pie").split("  "); c.drawText(pie[0], 240, 416, p); c.drawText(pie[1], 240, 444, p);
        } catch (JSONException e) { /* mapa incompleto: se dibuja en el siguiente segundo */ }
    }

    private void linea(Canvas c, JSONArray v, int desde, int ancho, int color) throws JSONException {
        if (v.length() < desde + 4) return;
        Path t = new Path(); t.moveTo(v.getInt(desde), v.getInt(desde + 1));
        for (int i = desde + 2; i + 1 < v.length(); i += 2) t.lineTo(v.getInt(i), v.getInt(i + 1));
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(ancho); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(color); c.drawPath(t, p);
    }
}
