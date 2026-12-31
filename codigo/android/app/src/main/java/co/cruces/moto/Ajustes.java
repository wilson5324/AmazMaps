package co.cruces.moto;

import android.content.Context;
import android.content.SharedPreferences;

/** Ajustes que eliges en el telefono y que el reloj recibe con cada posicion. */
final class Ajustes {
    static final String PANTALLA = "pantalla", TEMA = "tema", BRILLO = "brillo", DESARROLLO = "desarrollo";
    /** Segundos que dura encendida la pantalla del reloj. 0: siempre. */
    static final int[] SEGUNDOS = {15, 30, 60, 300, 0};
    static final int NORMAL = 15;

    private static SharedPreferences memoria(Context c) { return c.getSharedPreferences("cruces", Context.MODE_PRIVATE); }
    static int pantalla(Context c) { return memoria(c).getInt(PANTALLA, NORMAL); }
    /** Brillo del reloj, de 10 a 100, o -1 para usar el que tenga el reloj. */
    static int brillo(Context c) { return memoria(c).getInt(BRILLO, -1); }
    static boolean desarrollo(Context c) { return memoria(c).getBoolean(DESARROLLO, false); }
    static Tema tema(Context c) { return Tema.de(memoria(c).getString(TEMA, "")); }

    static String nombre(int segundos) {
        return segundos == 0 ? "Siempre encendida" : segundos < 60 ? segundos + " segundos" : segundos == 60 ? "1 minuto" : segundos / 60 + " minutos";
    }

    /** Añade los ajustes a la respuesta para el reloj: s, segundos de pantalla; m, tema; b, brillo; mu, musica si la esta viendo. */
    static String agregar(String respuesta, int segundos, Tema t, int brillo, String musica) {
        return respuesta.substring(0, respuesta.length() - 1) + ",\"s\":" + segundos + ",\"m\":\"" + t.id + "\",\"b\":" + brillo + (musica == null ? "" : ",\"mu\":" + musica) + "}";
    }
}
