package co.cruces.moto;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Direcciones colombianas, por ejemplo "Cra. 7 # 40-62". */
final class Direccion {
    private static final Pattern VIA = Pattern.compile("^(cl|cll|calle|cr|cra|kr|kra|carrera|ak|ac|av|avda|avenida|dg|diag|diagonal|tv|tr|trans|transv|transversal|auto|autopista)\\b.*", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern PLACA = Pattern.compile("(\\d+\\s*[a-z]?(?:\\s*bis)?(?:\\s*[a-z])?)\\s*-\\s*(\\d+)", Pattern.CASE_INSENSITIVE);

    /** "Cl. 1 # 2-3, Suba, Bogota" queda en "Cl. 1 # 2-3". */
    static String hastaComa(String s) { int i = s.indexOf(','); return (i > 0 ? s.substring(0, i) : s).trim(); }

    /** Numero de la placa sin espacios ("40-62"), o "" si el texto no es una direccion. */
    static String placa(String s) {
        String t = s.trim(); if (!VIA.matcher(t).matches()) return "";
        Matcher m = PLACA.matcher(t); return m.find() ? limpia(m.group()) : "";
    }
    static boolean tienePlaca(String s, String placa) {
        Matcher m = PLACA.matcher(s); while (m.find()) if (limpia(m.group()).equals(placa)) return true;
        return false;
    }
    private static String limpia(String s) { return s.replaceAll("\\s+", "").toUpperCase(Locale.ROOT); }
}
