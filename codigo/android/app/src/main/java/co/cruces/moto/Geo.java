package co.cruces.moto;

/** Pasa latitud y longitud a metros (x este, y norte) alrededor de un origen. Sirve para distancias urbanas. */
final class Geo {
    final double lat0, lon0, k;
    Geo(double lat0, double lon0) { this.lat0 = lat0; this.lon0 = lon0; k = 111320 * Math.cos(Math.toRadians(lat0)); }
    double x(double lon) { return (lon - lon0) * k; }
    double y(double lat) { return (lat - lat0) * 110574; }
    double lon(double x) { return lon0 + x / k; }
    double lat(double y) { return lat0 + y / 110574; }
}
