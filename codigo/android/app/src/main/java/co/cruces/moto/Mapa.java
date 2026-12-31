package co.cruces.moto;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import java.util.ArrayList;
import java.util.List;
import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.BackgroundLayer;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.FillLayer;
import org.maplibre.android.style.layers.Layer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.Geometry;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;

/** Mapa a pantalla completa: tu posicion, el destino y la ruta. */
final class Mapa {
    private static final String RUTA = "cruces-ruta", YO = "cruces-yo", DESTINO = "cruces-destino";
    private static final LatLng BOGOTA = new LatLng(4.65, -74.1);

    final MapView vista;
    private final Activity actividad; private final float dp; private final boolean noche; private final Tema tema;
    private MapLibreMap mapa; private Style estilo;
    private LatLng yo; private double rumbo; private boolean viaje, siguiendo = true, encuadrado, primera = true;
    private Ruta ruta; private Red.Lugar destino; private int arriba, abajo;

    /** alTocar: se llama cuando mueves el mapa con el dedo. */
    Mapa(Activity a, Bundle b, Tema t, Runnable alTocar) {
        actividad = a; tema = t; dp = a.getResources().getDisplayMetrics().density;
        noche = t != Tema.CLASICO || (a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        MapLibre.getInstance(a);
        vista = new MapView(a); vista.onCreate(b);
        vista.getMapAsync(m -> {
            mapa = m;
            m.getUiSettings().setTiltGesturesEnabled(false); m.getUiSettings().setCompassEnabled(false);
            m.addOnCameraMoveStartedListener(razon -> {
                if (razon == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) { siguiendo = false; alTocar.run(); }
            });
            m.moveCamera(CameraUpdateFactory.newLatLngZoom(BOGOTA, 11));
            margenes(arriba, abajo);
            m.setStyle(new Style.Builder().fromUri("https://tiles.openfreemap.org/styles/" + (noche ? "dark" : "liberty")), this::capas);
        });
    }

    boolean noche() { return noche; }

    /** El estilo oscuro trae las calles casi negras: se cambian por los tonos del tema. */
    private void aclarar(Style s) {
        for (Layer c : s.getLayers()) {
            String id = c.getId();
            if (c instanceof BackgroundLayer) { if (tema.mapaFondo != 0) c.setProperties(PropertyFactory.backgroundColor(tema.mapaFondo)); }
            else if (c instanceof SymbolLayer && (id.startsWith("highway_name") || id.startsWith("place_")))
                c.setProperties(PropertyFactory.textColor(id.startsWith("place_") ? 0xFFDDE1E8 : 0xFFB4BAC5), PropertyFactory.textHaloColor(tema.mapaBorde), PropertyFactory.textHaloWidth(1.5f));
            else if (c instanceof LineLayer && id.startsWith("highway_")) {
                if (id.equals("highway_path")) c.setProperties(PropertyFactory.lineColor(tema.sendero));
                else if (id.equals("highway_minor")) c.setProperties(PropertyFactory.lineColor(tema.menor));
                else if (id.endsWith("_casing")) c.setProperties(PropertyFactory.lineColor(tema.mapaBorde));
                else c.setProperties(PropertyFactory.lineColor(id.startsWith("highway_motorway") ? tema.autopista : tema.principal));
            } else if (c instanceof FillLayer && (id.equals("landuse_park") || id.equals("landcover_wood"))) c.setProperties(PropertyFactory.fillColor(tema.parque));
            else if (c instanceof FillLayer && id.equals("water") || id.equals("waterway")) {
                if (c instanceof FillLayer) c.setProperties(PropertyFactory.fillColor(tema.agua)); else c.setProperties(PropertyFactory.lineColor(tema.agua));
            }
        }
    }

    private void capas(Style s) {
        if (noche) aclarar(s);
        s.addSource(new GeoJsonSource(RUTA)); s.addSource(new GeoJsonSource(DESTINO)); s.addSource(new GeoJsonSource(YO));
        s.addLayer(linea("borde", 11, noche ? 0xFF000000 : 0xFF00753C)); s.addLayer(linea("linea", 7, tema.mapaRuta));
        s.addImage("pin", imagen(R.drawable.ic_destino, 0xFFE53935, 44));
        s.addLayer(new SymbolLayer(DESTINO, DESTINO).withProperties(PropertyFactory.iconImage("pin"), PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                PropertyFactory.iconAllowOverlap(true), PropertyFactory.iconIgnorePlacement(true)));
        s.addLayer(new CircleLayer(YO, YO).withProperties(PropertyFactory.circleRadius(8f), PropertyFactory.circleColor(0xFF2979FF),
                PropertyFactory.circleStrokeWidth(3f), PropertyFactory.circleStrokeColor(0xFFFFFFFF)));
        estilo = s; dibujar(); ubicarCamara(false);
    }

    private LineLayer linea(String id, float ancho, int color) {
        return new LineLayer("cruces-" + id, RUTA).withProperties(PropertyFactory.lineWidth(ancho), PropertyFactory.lineColor(color),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND));
    }

    private Bitmap imagen(int id, int color, int tam) {
        int n = Math.round(tam * dp); Drawable d = actividad.getDrawable(id).mutate(); d.setTint(color); d.setBounds(0, 0, n, n);
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); d.draw(new Canvas(b)); return b;
    }

    private void dibujar() {
        if (estilo == null) return;
        List<Point> p = new ArrayList<>();
        if (ruta != null) for (int i = 0; i < ruta.x.length; i++) p.add(Point.fromLngLat(ruta.geo.lon(ruta.x[i]), ruta.geo.lat(ruta.y[i])));
        poner(RUTA, p.size() > 1 ? LineString.fromLngLats(p) : null);
        poner(DESTINO, destino == null ? null : Point.fromLngLat(destino.lon, destino.lat));
        dibujarYo();
    }
    private void dibujarYo() { if (estilo != null) poner(YO, yo == null ? null : Point.fromLngLat(yo.getLongitude(), yo.getLatitude())); }

    private void poner(String id, Geometry g) {
        GeoJsonSource f = estilo.getSourceAs(id); if (f == null) return;
        if (g == null) f.setGeoJson(FeatureCollection.fromFeatures(new Feature[0])); else f.setGeoJson(g);
    }

    /** Espacio en pixeles que ocupan los paneles encima del mapa. */
    void margenes(int arriba, int abajo) {
        boolean cambio = this.arriba != arriba || this.abajo != abajo; this.arriba = arriba; this.abajo = abajo;
        if (mapa == null) return;
        int m = Math.round(8 * dp);
        mapa.getUiSettings().setLogoMargins(m * 2, 0, 0, abajo + m); mapa.getUiSettings().setAttributionMargins(m * 13, 0, 0, abajo + m);
        if (cambio) ubicarCamara(true);
    }

    void posicion(double lat, double lon, double rumbo) {
        yo = new LatLng(lat, lon); this.rumbo = rumbo; dibujarYo();
        if (siguiendo && !encuadrado) { ubicarCamara(!primera); primera = false; }
    }

    /** Sin destino muestra donde estas; con destino, la ruta completa; en viaje sigue tu posicion. */
    void mostrar(Ruta r, Red.Lugar d, boolean viaje) {
        if (r == ruta && d == destino && viaje == this.viaje) return;
        ruta = r; destino = d; this.viaje = viaje; encuadrado = !viaje && d != null; siguiendo = true;
        dibujar(); ubicarCamara(true);
    }

    void centrar() { siguiendo = true; ubicarCamara(true); }

    private void ubicarCamara(boolean suave) {
        if (mapa == null || !siguiendo) return;
        if (encuadrado) {
            LatLngBounds.Builder b = new LatLngBounds.Builder(); int n = 0;
            if (ruta != null) for (int i = 0; i < ruta.x.length; i++, n++) b.include(new LatLng(ruta.geo.lat(ruta.y[i]), ruta.geo.lon(ruta.x[i])));
            else { b.include(new LatLng(destino.lat, destino.lon)); n++; if (yo != null) { b.include(yo); n++; } }
            int m = Math.round(48 * dp);
            if (n > 1) mapa.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 0, 0, m, arriba + m, m, abajo + m), suave ? 700 : 1);
            else camara(new LatLng(destino.lat, destino.lon), 15, 0, suave ? 700 : 0);
        } else if (yo != null) camara(yo, viaje ? 16.5 : 15.5, viaje ? rumbo : 0, !suave ? 0 : viaje ? 950 : 500);
    }

    private void camara(LatLng centro, double zoom, double giro, int ms) {
        // En viaje tu posicion va mas abajo, para ver lo que viene
        double extra = viaje ? vista.getHeight() * 0.25 : 0;
        CameraPosition c = new CameraPosition.Builder().target(centro).zoom(zoom).bearing(giro).tilt(0).padding(0, arriba + extra, 0, abajo).build();
        if (ms == 0) mapa.moveCamera(CameraUpdateFactory.newCameraPosition(c)); else mapa.easeCamera(CameraUpdateFactory.newCameraPosition(c), ms);
    }
}
