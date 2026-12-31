package co.cruces.moto;

/** Medidas de la pantalla de cada reloj, en pixeles. */
final class Pantalla {
    static final Pantalla REDONDA = new Pantalla(480, 112, 378, 238, 340, 0.85, 112, 0.7, 1.4, 250, true);      // Active Max
    static final Pantalla BIP5 = new Pantalla(320, 73, 320, 188, 286, 0.62, 92, 0.5, 1.15, 95, false);           // Bip 5

    final int ancho, arriba, abajo, puntos;             // franja con mapa; puntos: detalle maximo
    final double centro, cruce, yo, marcha, alcance, menor, mayor; final boolean redonda;

    private Pantalla(int ancho, int arriba, int abajo, double cruce, double yo, double marcha, double alcance, double menor, double mayor, int puntos, boolean redonda) {
        this.ancho = ancho; this.arriba = arriba; this.abajo = abajo; this.centro = ancho / 2.0;
        this.cruce = cruce; this.yo = yo;               // altura del cruce al acercarte y de tu posicion en marcha
        this.marcha = marcha; this.alcance = alcance; this.menor = menor; this.mayor = mayor; // escalas en pixeles por metro
        this.puntos = puntos; this.redonda = redonda;
    }
    static Pantalla de(String nombre) { return "bip5".equals(nombre) ? BIP5 : REDONDA; }

    /** Donde puede terminar la flecha de la ruta sin que se corte. */
    boolean dentro(double x, double y) {
        if (redonda) return y > arriba + 26 && y < abajo - 2 && Math.hypot(x - 240, y - 240) < 206;
        return y > arriba + 20 && y < abajo - 2 && x > 18 && x < ancho - 18;
    }
}
