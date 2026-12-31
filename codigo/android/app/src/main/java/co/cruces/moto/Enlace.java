package co.cruces.moto;

import android.os.SystemClock;
import java.io.IOException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Conexion con el reloj. Queda abierta mientras la app este en pantalla o haya un viaje. */
final class Enlace {
    private static final Set<Object> duenos = new HashSet<>();
    private static Servidor servidor; private static volatile long vista = -1;

    static synchronized void abrir(Object dueno) throws IOException {
        if (servidor == null) servidor = new Servidor(new Servidor.Fuente() {
            @Override public String posicion(Map<String, String> m) {
                vista = SystemClock.elapsedRealtime(); ViajeService s = ViajeService.activo;
                return s != null ? s.posicion(m) : "{\"e\":\"sin_ruta\"}";
            }
            @Override public String mapa(Map<String, String> m) { ViajeService s = ViajeService.activo; return s != null ? s.mapa(Pantalla.de(m.get("reloj"))) : "{\"id\":-1}"; }
            @Override public String terminar(Map<String, String> m) { ViajeService s = ViajeService.activo; return s != null ? s.terminar(m) : "{\"ok\":0}"; }
        }, Servidor.PUERTO);
        duenos.add(dueno);
    }
    static synchronized void cerrar(Object dueno) {
        duenos.remove(dueno);
        if (duenos.isEmpty() && servidor != null) { servidor.cerrar(); servidor = null; }
    }
    /** El reloj pregunta cada segundo mientras tiene Cruces abierta. */
    static boolean relojConectado() { return vista >= 0 && SystemClock.elapsedRealtime() - vista < 4000; }
}
