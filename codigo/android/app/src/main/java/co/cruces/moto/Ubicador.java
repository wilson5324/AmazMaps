package co.cruces.moto;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Ubica direcciones con el servicio del telefono, que conoce las placas de Bogota mejor que OpenStreetMap. */
final class Ubicador {
    @SuppressWarnings("deprecation")   // la version sin espera exige Android 13; aqui ya se llama fuera de la pantalla
    static List<Red.Lugar> buscar(Context c, String direccion, double lat, double lon) {
        List<Red.Lugar> r = new ArrayList<>(); String placa = Direccion.placa(direccion);
        if (!Geocoder.isPresent()) return r;
        try {
            List<Address> l = new Geocoder(c, new Locale("es", "CO")).getFromLocationName(direccion, 3, lat - 1, lon - 1, lat + 1, lon + 1);
            if (l == null) return r;
            for (Address a : l) {
                String linea = a.getMaxAddressLineIndex() >= 0 ? a.getAddressLine(0) : "";
                if (!Direccion.tienePlaca(linea, placa)) continue;   // solo encontro la calle o la ciudad
                if (Math.hypot(new Geo(lat, lon).x(a.getLongitude()), (a.getLatitude() - lat) * 110574) > 150_000) continue;
                Red.Lugar x = new Red.Lugar(); x.nombre = Direccion.hastaComa(linea); x.lat = a.getLatitude(); x.lon = a.getLongitude();
                x.detalle = linea.length() > x.nombre.length() + 1 ? linea.substring(x.nombre.length() + 1).trim() : ""; r.add(x);
            }
        } catch (IOException | IllegalArgumentException e) { /* queda el otro buscador */ }
        return r;
    }
}
