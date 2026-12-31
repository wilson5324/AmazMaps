package co.cruces.moto;

/** Colores de la app. El reloj tiene los mismos temas, con el mismo id, en page/index.js. */
final class Tema {
    static final Tema CLASICO = new Tema("clasico", "Clásico");
    static final Tema VICE = new Tema("vice", "Vice, inspirado en GTA 6");
    static final Tema[] TODOS = {CLASICO, VICE};
    static {
        CLASICO.reloj(0xFF000000, 0xFF3C404A, 0xFF787E8A, 0xFF000000, 0xFF00E676, 0xFF000000, 0xFF3C404A);
        CLASICO.app(0xFF14181E, 0xFF1B2027, 0xFF2A313B, 0xFF06210F);
        CLASICO.mapa(0, 0xFF00C767, 0xFF14181E, 0xFF2A2F38, 0xFF3C424D, 0xFF626977, 0xFF7C8494, 0xFF1B2A22, 0xFF1B2C40);
        VICE.reloj(0xFF1A1430, 0xFF4A3F72, 0xFFA698D6, 0xFF0B0816, 0xFFFF4FA3, 0xFF0B0816, 0xFF6B3FA0);
        VICE.app(0xFF130E24, 0xFF1F1838, 0xFF332852, 0xFF2B0618);
        VICE.mapa(0xFF1A1430, 0xFFFF4FA3, 0xFF0B0816, 0xFF332B52, 0xFF4A3F72, 0xFF8577B5, 0xFFA698D6, 0xFF223A45, 0xFF17406B);
    }

    final String id, nombre;
    /** Lo que se dibuja en el reloj. */
    int fondo, calle, via, borde, ruta, franja, linea;
    /** Paneles y botones de la app. */
    int config, panel, alto, tinta;
    /** Mapa del telefono. mapaFondo = 0: el del estilo original. */
    int mapaFondo, mapaRuta, mapaBorde, sendero, menor, principal, autopista, parque, agua;

    private Tema(String id, String nombre) { this.id = id; this.nombre = nombre; }
    private void reloj(int fondo, int calle, int via, int borde, int ruta, int franja, int linea) {
        this.fondo = fondo; this.calle = calle; this.via = via; this.borde = borde; this.ruta = ruta; this.franja = franja; this.linea = linea;
    }
    private void app(int config, int panel, int alto, int tinta) { this.config = config; this.panel = panel; this.alto = alto; this.tinta = tinta; }
    private void mapa(int fondo, int ruta, int borde, int sendero, int menor, int principal, int autopista, int parque, int agua) {
        mapaFondo = fondo; mapaRuta = ruta; mapaBorde = borde; this.sendero = sendero; this.menor = menor; this.principal = principal;
        this.autopista = autopista; this.parque = parque; this.agua = agua;
    }

    static Tema de(String id) { for (Tema t : TODOS) if (t.id.equals(id)) return t; return CLASICO; }
}
