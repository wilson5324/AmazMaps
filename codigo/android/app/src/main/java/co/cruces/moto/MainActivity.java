package co.cruces.moto;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Mapa completo con el buscador abajo. Pasa por tres momentos: elegir destino, vista previa y viaje. */
public final class MainActivity extends Activity implements LocationListener {
    private static final int GRIS = 0xFFAAB2BD, AMBAR = 0xFFFFC107;
    private static final int RECIENTES = 3;
    private static final String ABIERTA = "configuracion", PAGINA = "pagina";
    static final int MENU = 0, RELOJ = 1, TRAYECTOS = 2, DESARROLLO = 3;   // paginas de la configuracion
    static boolean simular;   // se apaga al cerrar la app, para no simular un viaje real por descuido
    static Location fija;     // solo para pruebas: posicion que reemplaza al GPS

    private Tema tema;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final ExecutorService red = Executors.newSingleThreadExecutor();
    private Mapa mapa; private FrameLayout raiz, config; private ScrollView desplegable; private final ScrollView[] paginas = new ScrollView[4]; private int pagina; private Switch simulacion;
    private LinearLayout pie, lista, inicio, previa, viaje, giro, trayectos;
    private EditText buscador; private ImageView borrar, reloj; private MapaView copiaReloj;
    private TextView aviso, prevNombre, prevResumen, prevCalles, aceptar, giroDistancia, giroTitulo, viajeNombre, viajeResumen, viajeVelocidad, viajeReloj, simulando, datos, cancion;
    private Red.Lugar lugar; private Ruta ruta; private Location yo; private Voz prueba;
    private String compartida = ""; private int calculo, barraArriba; private boolean resultados, iniciando, huboViaje;
    private final Runnable refresco = new Runnable() { @Override public void run() { mostrar(); h.postDelayed(this, 1000); } };

    // ---------- Pantalla ----------

    @Override protected void onCreate(Bundle b) {
        tema = Ajustes.tema(this); if (tema == Tema.VICE) setTheme(R.style.AmazMaps_Vice);
        super.onCreate(b);
        raiz = new FrameLayout(this);
        mapa = new Mapa(this, b, tema, () -> { ocultarTeclado(); if (!resultados) ver(desplegable, false); });
        raiz.addView(mapa.vista, new FrameLayout.LayoutParams(-1, -1));

        giro = columna(); giro.setBackground(fondo(tema.panel, 24)); giro.setPadding(dp(20), dp(12), dp(20), dp(14));
        giroDistancia = texto(giro, 30, tema.ruta, true); giroTitulo = texto(giro, 19, tema.ruta, false);
        raiz.addView(giro, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        pie = columna(); raiz.addView(pie, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        reloj = icono(R.drawable.ic_reloj_no, "Reloj", () -> mensaje(Enlace.relojConectado() ? "Reloj conectado" : "Reloj desconectado. Abre AmazMaps en el reloj."));
        reloj.setBackground(tocable(tema.panel, 28)); LinearLayout.LayoutParams pw = new LinearLayout.LayoutParams(dp(56), dp(56)); pw.gravity = Gravity.END; pw.setMargins(0, 0, dp(12), dp(12)); pie.addView(reloj, pw);
        ImageView centrar = icono(R.drawable.ic_centrar, "Centrar el mapa", () -> mapa.centrar()); centrar.setBackground(tocable(tema.panel, 28));
        LinearLayout.LayoutParams pc = new LinearLayout.LayoutParams(dp(56), dp(56)); pc.gravity = Gravity.END; pc.setMargins(0, 0, dp(12), dp(12)); pie.addView(centrar, pc);

        LinearLayout panel = columna(); panel.setBackground(fondo(tema.panel, 28)); panel.setPadding(dp(12), dp(12), dp(12), dp(12)); panel.setClickable(true);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, -2); pp.setMargins(dp(8), 0, dp(8), dp(8)); pie.addView(panel, pp);
        simulando = texto(panel, 15, AMBAR, true); simulando.setPadding(dp(8), 0, dp(8), dp(8));
        aviso = texto(panel, 16, AMBAR, false); aviso.setPadding(dp(8), 0, dp(8), dp(10)); aviso("");
        crearInicio(panel); crearPrevia(panel); crearViaje(panel); crearConfiguracion();

        raiz.setOnApplyWindowInsetsListener((v, i) -> {
            barraArriba = i.getSystemWindowInsetTop(); pie.setPadding(0, 0, 0, i.getSystemWindowInsetBottom());
            ((FrameLayout.LayoutParams) giro.getLayoutParams()).setMargins(dp(8), barraArriba + dp(8), dp(8), 0); giro.requestLayout();
            config.setPadding(0, barraArriba, 0, i.getSystemWindowInsetBottom()); return i;
        });
        View.OnLayoutChangeListener medir = (v, a, c, d, e, f, g, j, k) -> h.post(this::margenes);
        panel.addOnLayoutChangeListener(medir); giro.addOnLayoutChangeListener(medir);
        setContentView(raiz);
        if (Build.VERSION.SDK_INT >= 30 && !mapa.noche()) getWindow().getInsetsController().setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
        recientes(); mostrar();
        if (!permiso()) pedirPermiso();
        if (b == null) recibir(getIntent());
        else if (b.containsKey(ABIERTA)) { configuracion(true); abrirPagina(b.getInt(PAGINA)); config.post(() -> paginas[pagina].scrollTo(0, b.getInt(ABIERTA))); }   // al cambiar de tema
    }

    private void margenes() {
        int alto = raiz.getHeight(); if (alto == 0) return;
        mapa.margenes(giro.getVisibility() == View.VISIBLE ? giro.getBottom() : barraArriba, alto - pie.getTop() - pie.getChildAt(2).getTop());
    }

    private void crearInicio(LinearLayout panel) {
        inicio = columna(); panel.addView(inicio);
        desplegable = new ScrollView(this) {
            @Override protected void onMeasure(int w, int alto) { super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(dp(264), View.MeasureSpec.AT_MOST)); }
        };
        lista = columna(); lista.setPadding(0, 0, 0, dp(8)); desplegable.addView(lista); inicio.addView(desplegable);
        LinearLayout fila = fila(); inicio.addView(fila);

        LinearLayout caja = fila(); caja.setBackground(fondo(tema.alto, 28)); caja.setPadding(dp(16), 0, dp(4), 0);
        ImageView lupa = new ImageView(this); lupa.setImageResource(R.drawable.ic_buscar); lupa.setColorFilter(GRIS); caja.addView(lupa, new LinearLayout.LayoutParams(dp(24), dp(24)));
        buscador = new EditText(this); buscador.setHint("¿A dónde vas?"); buscador.setTextColor(Color.WHITE); buscador.setHintTextColor(GRIS); buscador.setTextSize(18);
        buscador.setBackground(null); buscador.setPadding(dp(12), 0, dp(4), 0);
        buscador.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES); buscador.setSingleLine(true); buscador.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        buscador.setOnEditorActionListener((v, a, e) -> { buscar(); return true; });
        buscador.setOnClickListener(v -> ver(desplegable, lista.getChildCount() > 0));
        buscador.setOnFocusChangeListener((v, si) -> { if (si) ver(desplegable, lista.getChildCount() > 0); });
        buscador.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { ver(borrar, s.length() > 0); if (s.length() == 0) { resultados = false; aviso(""); recientes(); } }
        });
        caja.addView(buscador, new LinearLayout.LayoutParams(0, dp(56), 1));
        borrar = icono(R.drawable.ic_borrar, "Borrar la búsqueda", () -> buscador.setText("")); ver(borrar, false);
        caja.addView(borrar, new LinearLayout.LayoutParams(dp(48), dp(48)));
        fila.addView(caja, new LinearLayout.LayoutParams(0, -2, 1)); fila.addView(engranaje());
    }

    private void crearPrevia(LinearLayout panel) {
        previa = columna(); previa.setPadding(dp(8), dp(4), dp(8), 0); panel.addView(previa);
        prevNombre = texto(previa, 18, Color.WHITE, true); prevNombre.setMaxLines(2); prevNombre.setEllipsize(TextUtils.TruncateAt.END);
        prevResumen = texto(previa, 28, tema.ruta, true); prevCalles = texto(previa, 16, GRIS, false);
        texto(previa, 13, GRIS, false).setText("Tiempo aproximado, sin contar el tráfico.");
        LinearLayout f = fila(); f.setPadding(0, dp(14), 0, 0); previa.addView(f);
        boton(f, "Cancelar", tema.alto, Color.WHITE, 2, this::cancelar);
        aceptar = boton(f, "", tema.ruta, tema.tinta, 3, () -> { if (ruta == null) calcular(); else iniciar(); });
    }

    private void crearViaje(LinearLayout panel) {
        viaje = columna(); panel.addView(viaje);
        viajeNombre = texto(viaje, 16, GRIS, false); viajeNombre.setSingleLine(true); viajeNombre.setEllipsize(TextUtils.TruncateAt.END);
        viajeResumen = texto(viaje, 24, Color.WHITE, true); viajeVelocidad = texto(viaje, 16, Color.WHITE, false); viajeReloj = texto(viaje, 15, GRIS, false);
        for (TextView t : new TextView[]{viajeNombre, viajeResumen, viajeVelocidad, viajeReloj}) t.setPadding(dp(8), dp(2), dp(8), dp(2));
        LinearLayout f = fila(); f.setPadding(0, dp(10), 0, 0); viaje.addView(f);
        boton(f, "Terminar viaje", 0xFFD32F2F, Color.WHITE, 1, () -> { stopService(new Intent(this, ViajeService.class)); h.postDelayed(this::mostrar, 200); });
        f.addView(engranaje());
    }

    private void crearConfiguracion() {
        config = new FrameLayout(this); config.setBackgroundColor(tema.config); config.setClickable(true);
        crearMenu(); crearReloj(); crearTrayectos(); crearDesarrollo();
        raiz.addView(config, new FrameLayout.LayoutParams(-1, -1)); ver(config, false);
    }

    private void crearMenu() {
        LinearLayout c = pagina(MENU, "Configuración");
        seccion(c, "Guía");
        interruptor(c, "Guía por voz", Voz.activada(this)).setOnCheckedChangeListener((v, si) -> {
            memoria().edit().putBoolean(Voz.AJUSTE, si).apply(); if (!si && ViajeService.activo != null) ViajeService.activo.callar();
        });

        seccion(c, "Tema");
        List<String> temas = new ArrayList<>(); for (Tema x : Tema.TODOS) temas.add(x.nombre);
        opciones(c, temas, Arrays.asList(Tema.TODOS).indexOf(tema), i -> {
            if (Tema.TODOS[i] == tema) return;
            memoria().edit().putString(Ajustes.TEMA, Tema.TODOS[i].id).apply(); recreate();
        });
        texto(c, 14, GRIS, false).setText("Cambia los colores del teléfono y del reloj.");

        seccion(c, "Más opciones");
        entrada(c, "Ajustes del reloj", "Pantalla, brillo y música", RELOJ);
        entrada(c, "Trayectos", "Tus viajes y su velocidad", TRAYECTOS);
        Switch modo = interruptor(c, "Modo desarrollador", Ajustes.desarrollo(this));
        ((LinearLayout.LayoutParams) modo.getLayoutParams()).topMargin = dp(12);
        View desarrollo = entrada(c, "Opciones de desarrollador", "Voz, simulación, datos del viaje y batería", DESARROLLO);
        ver(desarrollo, Ajustes.desarrollo(this));
        modo.setOnCheckedChangeListener((v, si) -> {
            memoria().edit().putBoolean(Ajustes.DESARROLLO, si).apply(); ver(desarrollo, si);
            if (!si) simulacion.setChecked(false);   // sin el menu no habria donde apagarla
        });

        TextView a = texto(c, 12, GRIS, false); a.setPadding(0, dp(24), 0, 0);
        a.setText("Mapa: OpenFreeMap © OpenMapTiles, datos de © OpenStreetMap. Rutas: Valhalla (FOSSGIS). Búsqueda: Photon y el localizador de Android.");
    }

    private void crearReloj() {
        LinearLayout c = pagina(RELOJ, "Ajustes del reloj");
        seccion(c, "Tiempo de pantalla encendida");
        List<String> tiempos = new ArrayList<>(); int elegido = 0;
        for (int i = 0; i < Ajustes.SEGUNDOS.length; i++) { tiempos.add(Ajustes.nombre(Ajustes.SEGUNDOS[i])); if (Ajustes.SEGUNDOS[i] == Ajustes.pantalla(this)) elegido = i; }
        opciones(c, tiempos, elegido, i -> memoria().edit().putInt(Ajustes.PANTALLA, Ajustes.SEGUNDOS[i]).apply());
        texto(c, 14, GRIS, false).setText("Al girar la muñeca, el reloj vuelve a mostrar el mapa. Para eso activa en el reloj el encendido al levantar la muñeca. "
                + "Con la pantalla apagada, el reloj puede no vibrar en los cruces; la guía por voz sigue sonando.");

        seccion(c, "Brillo");
        int b = Ajustes.brillo(this);
        Switch propio = interruptor(c, "Usar el brillo del reloj", b < 0);
        LinearLayout ajuste = columna(); c.addView(ajuste); ver(ajuste, b >= 0);
        TextView nivel = texto(ajuste, 17, Color.WHITE, false);
        SeekBar barra = new SeekBar(this); barra.setMax(9); barra.setSaveEnabled(false); barra.setProgressTintList(ColorStateList.valueOf(tema.ruta)); barra.setThumbTintList(ColorStateList.valueOf(tema.ruta));
        barra.setContentDescription("Brillo del reloj"); barra.setProgress((b < 0 ? 70 : b) / 10 - 1); nivel.setText(nombreBrillo(barra)); ajuste.addView(barra, new LinearLayout.LayoutParams(-1, dp(56)));
        barra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { nivel.setText(nombreBrillo(s)); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { memoria().edit().putInt(Ajustes.BRILLO, porciento(s)).apply(); }
        });
        propio.setOnCheckedChangeListener((v, si) -> { ver(ajuste, !si); memoria().edit().putInt(Ajustes.BRILLO, si ? -1 : porciento(barra)).apply(); });
        texto(c, 14, GRIS, false).setText("Solo cambia mientras AmazMaps está abierta en el reloj. Al salir vuelve el brillo de antes.");

        seccion(c, "Música");
        texto(c, 14, GRIS, false).setText("En el reloj, desliza a la derecha para controlar la música del teléfono y a la izquierda para volver al mapa.");
        cancion = texto(c, 16, Color.WHITE, false); cancion.setPadding(0, dp(12), 0, 0);
        ancho(c, "Permiso para el nombre", () -> new AlertDialog.Builder(this).setTitle("Nombre de la canción")
                .setMessage("Android lo muestra solo a las apps con acceso a las notificaciones, un permiso amplio. AmazMaps lo usa únicamente para saber qué canción suena; no lee ni guarda tus notificaciones.\n\nEs opcional: los botones de la música funcionan sin él.")
                .setNegativeButton("Cancelar", null).setPositiveButton("Abrir ajustes", (d, w) -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))).show());
    }
    private static int porciento(SeekBar s) { return (s.getProgress() + 1) * 10; }
    private static String nombreBrillo(SeekBar s) { return "Brillo: " + porciento(s) + " %"; }

    private void crearTrayectos() {
        LinearLayout c = pagina(TRAYECTOS, "Trayectos");
        interruptor(c, "Guardar la velocidad", Trayectos.activado(this)).setOnCheckedChangeListener((v, si) -> {
            memoria().edit().putBoolean(Trayectos.AJUSTE, si).apply(); mostrar();
        });
        texto(c, 14, GRIS, false).setText("Al terminar cada viaje guarda la velocidad promedio y la máxima. El promedio no cuenta el tiempo detenido.");
        trayectos = columna(); c.addView(trayectos);
        ancho(c, "Borrar los trayectos", () -> {
            if (Trayectos.leer(this).isEmpty()) { mensaje("No hay trayectos guardados"); return; }
            new AlertDialog.Builder(this).setTitle("¿Borrar todos los trayectos?").setMessage("No se pueden recuperar.")
                    .setNegativeButton("Cancelar", null).setPositiveButton("Borrar", (d, w) -> { Trayectos.borrar(this); listarTrayectos(); }).show();
        });
    }

    private void crearDesarrollo() {
        LinearLayout c = pagina(DESARROLLO, "Opciones de desarrollador");
        seccion(c, "Voz");
        ancho(c, "Probar la voz", () -> {
            if (prueba == null) prueba = new Voz(this);
            prueba.decir("En 300 metros, en la rotonda, toma la cuarta salida");
            h.postDelayed(() -> { if (!prueba.problema.isEmpty()) mensaje(prueba.problema); }, 1500);
        });

        seccion(c, "Simulación");
        simulacion = interruptor(c, "Simular el recorrido", simular); simulacion.setOnCheckedChangeListener((v, si) -> { simular = si; mostrar(); });
        texto(c, 14, GRIS, false).setText("El viaje avanza solo a 35 km/h, sin usar el GPS. Se apaga al cerrar la app.");

        seccion(c, "Datos del viaje");
        copiaReloj = new MapaView(this, tema); LinearLayout.LayoutParams pr = new LinearLayout.LayoutParams(-1, dp(300)); pr.topMargin = dp(8); c.addView(copiaReloj, pr);
        datos = texto(c, 15, Color.WHITE, false); datos.setPadding(0, dp(8), 0, dp(4));
        ancho(c, "Copiar datos del viaje", () -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("datos", ViajeService.medidor.resumen())); mensaje("Datos copiados");
        });

        seccion(c, "Batería");
        ancho(c, "Ajustes de batería", () -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null))));
    }

    /** Una pagina de la configuracion, con su titulo y el boton de volver. */
    private LinearLayout pagina(int n, String titulo) {
        ScrollView s = new ScrollView(this); s.setSaveEnabled(false); LinearLayout c = columna(); c.setPadding(dp(20), dp(8), dp(20), dp(24)); s.addView(c);
        LinearLayout f = fila(); f.addView(icono(R.drawable.ic_volver, "Volver", this::atras), new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView t = texto(f, 22, Color.WHITE, true); t.setText(titulo); t.setPadding(dp(8), 0, 0, 0); c.addView(f);
        paginas[n] = s; config.addView(s, new FrameLayout.LayoutParams(-1, -1)); ver(s, n == MENU); return c;
    }

    private View entrada(LinearLayout c, String titulo, String detalle, int destino) {
        LinearLayout f = fila(); f.setBackground(tocable(tema.panel, 16)); f.setPadding(dp(16), dp(12), dp(16), dp(12)); f.setOnClickListener(v -> abrirPagina(destino));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(8); c.addView(f, p);
        LinearLayout l = columna(); f.addView(l, new LinearLayout.LayoutParams(0, -2, 1));
        texto(l, 18, Color.WHITE, false).setText(titulo); texto(l, 14, GRIS, false).setText(detalle);
        ImageView i = new ImageView(this); i.setImageResource(R.drawable.ic_volver); i.setRotation(180); i.setColorFilter(GRIS); f.addView(i, new LinearLayout.LayoutParams(dp(24), dp(24))); return f;
    }

    void abrirPagina(int n) {
        pagina = n; if (n == TRAYECTOS) listarTrayectos();
        if (n != MENU) paginas[n].scrollTo(0, 0);
        for (int i = 0; i < paginas.length; i++) ver(paginas[i], i == n);
        mostrar();
    }
    private void atras() { if (pagina != MENU) abrirPagina(MENU); else configuracion(false); }

    void configuracion(boolean si) { ocultarTeclado(); if (si) { paginas[MENU].scrollTo(0, 0); abrirPagina(MENU); } ver(config, si); mostrar(); }

    private void listarTrayectos() {
        trayectos.removeAllViews(); List<Trayectos.Trayecto> l = Trayectos.leer(this);
        if (l.isEmpty()) { TextView t = texto(trayectos, 15, GRIS, false); t.setText("Aún no hay trayectos guardados."); t.setPadding(0, dp(12), 0, 0); return; }
        for (Trayectos.Trayecto x : l) {
            LinearLayout f = columna(); f.setBackground(fondo(tema.panel, 16)); f.setPadding(dp(14), dp(10), dp(14), dp(10));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(8); trayectos.addView(f, p);
            TextView n = texto(f, 16, Color.WHITE, true); n.setText(x.destino); n.setSingleLine(true); n.setEllipsize(TextUtils.TruncateAt.END);
            texto(f, 13, GRIS, false).setText(x.detalle());
            texto(f, 15, tema.ruta, true).setText(x.velocidades());
        }
    }

    /** Resumen del viaje que acaba de terminar, aqui o desde el reloj. */
    private void resumenTrayecto() {
        Trayectos.Trayecto t = ViajeService.terminado; if (t == null || isFinishing()) return;
        ViajeService.terminado = null;
        new AlertDialog.Builder(this).setTitle("Trayecto guardado")
                .setMessage(t.titulo() + "\n" + t.recorrido() + "\n\nVelocidad promedio: " + Velocidad.kmh(t.promedio) + "\nVelocidad máxima: " + Velocidad.kmh(t.maxima))
                .setPositiveButton("Listo", null).show();
        if (config.getVisibility() == View.VISIBLE) listarTrayectos();
    }

    @Override public void onBackPressed() {
        if (config.getVisibility() == View.VISIBLE) atras();
        else if (lugar != null && ViajeService.activo == null) cancelar();
        else if (resultados) buscador.setText("");
        else super.onBackPressed();
    }

    // ---------- Destino ----------

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); recibir(i); }

    /** Destino compartido desde Google Maps u otra app de mapas. */
    private void recibir(Intent i) {
        String t = Intent.ACTION_SEND.equals(i.getAction()) ? i.getStringExtra(Intent.EXTRA_TEXT)
                : Intent.ACTION_VIEW.equals(i.getAction()) && i.getData() != null ? i.getDataString() : null;
        if (t == null) return;
        ver(config, false);
        if (ViajeService.activo != null) { mensaje("Termina el viaje actual para elegir otro destino"); return; }
        cancelar(); aviso("Abriendo el lugar…");
        red.execute(() -> {
            try {
                Compartido c = Compartido.resolver(t);
                h.post(() -> {
                    aviso("");
                    if (c.ubicado()) { Red.Lugar l = new Red.Lugar(); l.nombre = c.nombre.isEmpty() ? "Lugar compartido" : c.nombre; l.detalle = ""; l.lat = c.lat; l.lon = c.lon; elegido(l); }
                    else if (!c.nombre.isEmpty()) { buscador.setText(c.nombre); compartida = c.completa; buscar(); }
                    else aviso("No encontré un lugar en lo que compartiste.");
                });
            } catch (IOException | RuntimeException e) { h.post(() -> aviso("No pude abrir el enlace. Revisa el internet.")); }
        });
    }

    private void buscar() {
        String q = buscador.getText().toString().trim(); if (q.isEmpty()) return;
        ocultarTeclado(); aviso("Buscando…");
        double la = yo == null ? 4.65 : yo.getLatitude(), lo = yo == null ? -74.1 : yo.getLongitude();
        // Si la direccion vino de Google Maps, se ubica con su barrio y ciudad
        String completa = Direccion.hastaComa(compartida).equals(q) ? compartida : q;
        red.execute(() -> {
            try {
                List<Red.Lugar> r = new ArrayList<>(); IOException fallo = null;
                if (!Direccion.placa(q).isEmpty()) r.addAll(Ubicador.buscar(this, completa, la, lo));
                try { r.addAll(new Red(getCacheDir()).buscar(q, la, lo)); } catch (IOException e) { fallo = e; }
                if (r.isEmpty() && fallo != null) throw fallo;
                h.post(() -> {
                    if (!buscador.getText().toString().trim().equals(q)) return;   // ya escribiste otra cosa
                    aviso(r.isEmpty() ? "Sin resultados. Prueba con otro nombre o compártelo desde Google Maps." : "");
                    resultados = true; listar("", r, R.drawable.ic_destino);
                });
            } catch (IOException | JSONException | RuntimeException e) { h.post(() -> aviso("No pude buscar. Revisa el internet.")); }
        });
    }

    private void listar(String encabezado, List<Red.Lugar> l, int dibujo) {
        lista.removeAllViews();
        if (!encabezado.isEmpty() && !l.isEmpty()) { TextView t = texto(lista, 14, GRIS, true); t.setText(encabezado); t.setPadding(dp(8), 0, 0, dp(4)); }
        for (Red.Lugar x : l) {
            LinearLayout f = fila(); f.setBackground(tocable(tema.panel, 16)); f.setPadding(dp(8), dp(6), dp(8), dp(6)); f.setMinimumHeight(dp(58)); f.setOnClickListener(v -> elegido(x));
            ImageView i = new ImageView(this); i.setImageResource(dibujo); i.setColorFilter(GRIS); f.addView(i, new LinearLayout.LayoutParams(dp(24), dp(24)));
            LinearLayout c = columna(); c.setPadding(dp(14), 0, 0, 0); f.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
            TextView n = texto(c, 17, Color.WHITE, false); n.setText(x.nombre); n.setSingleLine(true); n.setEllipsize(TextUtils.TruncateAt.END);
            if (!x.detalle.isEmpty()) { TextView d = texto(c, 14, GRIS, false); d.setText(x.detalle); d.setSingleLine(true); d.setEllipsize(TextUtils.TruncateAt.END); }
            lista.addView(f);
        }
        desplegable.scrollTo(0, 0); ver(desplegable, !l.isEmpty());
    }

    private SharedPreferences memoria() { return getSharedPreferences("cruces", MODE_PRIVATE); }

    private List<Red.Lugar> leerRecientes() {
        List<Red.Lugar> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(memoria().getString("recientes", "[]"));
            for (int i = 0; i < a.length() && i < RECIENTES; i++) {
                JSONObject o = a.getJSONObject(i); Red.Lugar l = new Red.Lugar();
                l.nombre = o.getString("n"); l.detalle = o.optString("d"); l.lat = o.getDouble("a"); l.lon = o.getDouble("o"); r.add(l);
            }
        } catch (JSONException e) { /* lista dañada: se empieza de nuevo */ }
        return r;
    }
    private void recientes() { listar("Últimas rutas", leerRecientes(), R.drawable.ic_reciente); }

    private void recordar(Red.Lugar l) {
        List<Red.Lugar> r = leerRecientes(); r.removeIf(x -> Math.abs(x.lat - l.lat) < 1e-4 && Math.abs(x.lon - l.lon) < 1e-4); r.add(0, l);
        JSONArray a = new JSONArray();
        try { for (Red.Lugar x : r.subList(0, Math.min(RECIENTES, r.size()))) a.put(new JSONObject().put("n", x.nombre).put("d", x.detalle).put("a", x.lat).put("o", x.lon)); }
        catch (JSONException e) { return; }
        memoria().edit().putString("recientes", a.toString()).apply();
    }

    // ---------- Vista previa ----------

    void elegido(Red.Lugar l) { ocultarTeclado(); lugar = l; ruta = null; mostrar(); calcular(); }

    private void calcular() {
        aviso(""); Red.Lugar l = lugar; int n = ++calculo; activo(aceptar, false); aceptar.setText(textoAceptar());
        if (yo == null) {
            prevResumen.setText("Buscando tu ubicación…");
            prevCalles.setText(permiso() ? "Sal a cielo abierto si tarda mucho." : "Falta el permiso de ubicación.");
            if (!permiso()) pedirPermiso();
            return;
        }
        prevResumen.setText("Calculando…"); prevCalles.setText("");
        double la = yo.getLatitude(), lo = yo.getLongitude(), rumbo = yo.hasBearing() && yo.getSpeed() > 2.5 ? yo.getBearing() : -1;
        red.execute(() -> {
            Ruta r = null;
            try { r = new Red(getCacheDir()).ruta(la, lo, rumbo, l.lat, l.lon); } catch (IOException | JSONException | RuntimeException e) { /* se avisa abajo */ }
            Ruta lista = r;
            h.post(() -> {
                if (n != calculo || lugar != l) return;
                ruta = lista; activo(aceptar, true);
                if (lista == null) {
                    prevResumen.setText("Sin ruta"); prevCalles.setText("No pude calcularla. Revisa el internet y vuelve a intentarlo."); aceptar.setText("Reintentar");
                } else {
                    prevResumen.setText(Ruta.duracion(lista.segundos) + "  ·  " + Ruta.distancia(lista.largo));
                    prevCalles.setText(lista.calles.isEmpty() ? "" : "Por " + lista.calles);
                }
                mostrar();
            });
        });
    }
    private String textoAceptar() { return simular ? "Simular viaje" : "Iniciar viaje"; }

    private void cancelar() {
        calculo++; lugar = null; ruta = null; iniciando = false; compartida = ""; resultados = false;
        buscador.setText(""); buscador.clearFocus(); aviso(""); recientes(); mostrar();
        if (yo != null) mapa.posicion(yo.getLatitude(), yo.getLongitude(), 0);
    }

    void iniciar() {
        if (!permiso()) { pedirPermiso(); return; }
        if (lugar == null || iniciando) return;
        iniciando = true; recordar(lugar); ViajeService.preparada = ruta; ViajeService.error = "";
        startForegroundService(new Intent(this, ViajeService.class).putExtra(ViajeService.LAT, lugar.lat).putExtra(ViajeService.LON, lugar.lon)
                .putExtra(ViajeService.NOMBRE, lugar.nombre).putExtra(ViajeService.SIMULAR, simular));
        h.postDelayed(this::mostrar, 300); h.postDelayed(() -> { iniciando = false; mostrar(); }, 4000);
    }

    // ---------- Permiso y ubicacion ----------

    private boolean permiso() { return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED; }
    private void pedirPermiso() {
        List<String> p = new ArrayList<>(List.of(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION));
        if (Build.VERSION.SDK_INT >= 33) p.add(Manifest.permission.POST_NOTIFICATIONS);
        requestPermissions(p.toArray(new String[0]), 1);
    }
    @Override public void onRequestPermissionsResult(int r, String[] p, int[] g) {
        if (permiso()) { aviso(""); escuchar(); } else aviso("Necesito el permiso de ubicación precisa para mostrarte el mapa y guiarte.");
    }

    @SuppressLint("MissingPermission")   // permiso() lo comprueba
    private void escuchar() {
        if (fija != null) { onLocationChanged(fija); return; }
        if (!permiso()) return;
        LocationManager lm = getSystemService(LocationManager.class); lm.removeUpdates(this);
        for (String p : lm.getProviders(true)) {
            Location l = lm.getLastKnownLocation(p); if (l != null) onLocationChanged(l);
            if (!p.equals(LocationManager.PASSIVE_PROVIDER)) lm.requestLocationUpdates(p, 2000, 2, this, Looper.getMainLooper());
        }
    }

    @Override public void onLocationChanged(Location l) {
        if (yo != null && l != fija) {
            long dif = (l.getElapsedRealtimeNanos() - yo.getElapsedRealtimeNanos()) / 1_000_000;
            if (dif < 0 || (dif < 8000 && l.getAccuracy() > yo.getAccuracy() * 2)) return;   // mas vieja o mucho menos precisa
        }
        boolean esperaba = yo == null && lugar != null && ruta == null; yo = l;
        if (ViajeService.activo == null) mapa.posicion(l.getLatitude(), l.getLongitude(), 0);
        if (esperaba) calcular();
    }
    @Override public void onProviderDisabled(String p) { if (p.equals(LocationManager.GPS_PROVIDER)) aviso("La ubicación del teléfono está apagada."); }
    @Override public void onProviderEnabled(String p) { if (p.equals(LocationManager.GPS_PROVIDER)) aviso(""); }
    @Override public void onStatusChanged(String p, int s, Bundle b) { }

    // ---------- Estado ----------

    private void mostrar() {
        boolean conectado = Enlace.relojConectado();
        reloj.setImageResource(conectado ? R.drawable.ic_reloj : R.drawable.ic_reloj_no); reloj.setColorFilter(conectado ? tema.ruta : GRIS);
        reloj.setContentDescription(conectado ? "Reloj conectado" : "Reloj desconectado");
        ViajeService s = ViajeService.activo;
        if (s != null) { iniciando = false; lugar = null; ruta = null; huboViaje = true; }
        else if (huboViaje) { huboViaje = false; cancelar(); return; }   // el viaje termino, aqui o desde el reloj
        else resumenTrayecto();
        ver(viaje, s != null); ver(previa, s == null && lugar != null); ver(inicio, s == null && lugar == null);
        ver(simulando, s != null ? s.simulado : simular); simulando.setText(s != null ? "Simulación en curso" : "Simulación activada");
        if (s != null) aviso(ViajeService.error.isEmpty() ? s.problemaVoz() : ViajeService.error);
        else if (!ViajeService.error.isEmpty()) { aviso(ViajeService.error); ViajeService.error = ""; }
        if (s == null) {
            ver(giro, false); ver(copiaReloj, false);
            if (lugar != null) { prevNombre.setText(lugar.detalle.isEmpty() ? lugar.nombre : lugar.nombre + ", " + lugar.detalle); if (ruta != null) aceptar.setText(textoAceptar()); }
            mapa.mostrar(ruta, lugar, false);
        } else enViaje(s);
        cancion.setText(Musica.permitido(this) ? "El reloj muestra el nombre de la canción." : "El reloj no muestra el nombre de la canción.");
        String r = ViajeService.medidor.resumen(); datos.setText(r.isEmpty() ? "Aquí verás los datos de tu próximo viaje con el reloj." : r);
    }

    private void enViaje(ViajeService s) {
        long ahora = SystemClock.elapsedRealtime(), d = ViajeService.medidor.desdeUltima(ahora);
        mapa.mostrar(s.ruta(), s.destino(), true);
        double[] p = s.motor.donde(ahora); if (p != null) mapa.posicion(p[0], p[1], p[2]);
        viajeNombre.setText("Hacia " + s.nombre);
        viajeReloj.setText(d < 0 ? "Abre AmazMaps en el reloj" : d < Medidor.CORTE ? "Reloj conectado" : "Reloj sin señal hace " + d / 1000 + " s");
        viajeReloj.setTextColor(d >= 0 && d < Medidor.CORTE ? tema.ruta : AMBAR);
        String e = ""; boolean guia = false;
        try {
            JSONObject o = new JSONObject(s.estado(-1, ahora));
            switch (o.getString("e")) {
                case "gps": e = "Buscando GPS…"; break;
                case "calculando": e = "Preparando la ruta…"; break;
                case "sin_internet": e = "Sin internet"; break;
                case "llego": e = "Llegaste"; break;
                case "fuera": e = "Recalculando…"; break;
                default:
                    guia = true; e = o.getString("pie").replace("  ", "  ·  "); String c = o.optString("c");
                    giroDistancia.setText(Ruta.distancia(o.getInt("d"))); giroTitulo.setText(o.getString("t") + (c.isEmpty() ? "" : "  ·  " + c));
            }
        } catch (JSONException x) { guia = false; }
        Velocidad v = s.velocidad; boolean hay = Trayectos.activado(this) && v.distancia() >= 50;
        ver(viajeVelocidad, hay); if (hay) viajeVelocidad.setText("Promedio " + Velocidad.kmh(v.promedio()) + "  ·  Máxima " + Velocidad.kmh(v.maxima()));
        ver(giro, guia); viajeResumen.setText(e); ver(copiaReloj, true);
        if (config.getVisibility() == View.VISIBLE && pagina == DESARROLLO) copiaReloj.actualizar(s, ahora);
    }

    // ---------- Piezas ----------

    private static void ver(View v, boolean si) { int n = si ? View.VISIBLE : View.GONE; if (v.getVisibility() != n) v.setVisibility(n); }
    private static void activo(View v, boolean si) { v.setEnabled(si); v.setAlpha(si ? 1 : 0.4f); }
    private void aviso(String s) { aviso.setText(s); ver(aviso, !s.isEmpty()); }
    private void mensaje(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private void ocultarTeclado() { getSystemService(InputMethodManager.class).hideSoftInputFromWindow(raiz.getWindowToken(), 0); buscador.clearFocus(); }
    private LinearLayout columna() { LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); return c; }
    private LinearLayout fila() { LinearLayout f = new LinearLayout(this); f.setGravity(Gravity.CENTER_VERTICAL); return f; }
    private TextView texto(LinearLayout c, int tam, int color, boolean negrita) {
        TextView t = new TextView(this); t.setTextSize(tam); t.setTextColor(color); if (negrita) t.setTypeface(Typeface.DEFAULT_BOLD); c.addView(t); return t;
    }
    private GradientDrawable fondo(int color, int radio) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radio)); return g; }
    private Drawable tocable(int color, int radio) { return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), fondo(color, radio), null); }
    private ImageView icono(int id, String descripcion, Runnable r) {
        ImageView i = new ImageView(this); i.setImageResource(id); i.setColorFilter(Color.WHITE); i.setScaleType(ImageView.ScaleType.CENTER);
        i.setBackground(tocable(0, 24)); i.setContentDescription(descripcion); i.setOnClickListener(v -> r.run()); return i;
    }
    private View engranaje() {
        ImageView i = icono(R.drawable.ic_ajustes, "Configuración", () -> configuracion(true)); i.setBackground(tocable(tema.alto, 28));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(56), dp(56)); p.setMarginStart(dp(8)); i.setLayoutParams(p); return i;
    }
    private TextView boton(LinearLayout f, String s, int color, int tinta, int peso, Runnable r) {
        TextView b = new TextView(this); b.setText(s); b.setTextSize(18); b.setTextColor(tinta); b.setTypeface(Typeface.DEFAULT_BOLD); b.setGravity(Gravity.CENTER);
        b.setBackground(tocable(color, 28)); b.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(56), peso); if (f.getChildCount() > 0) p.setMarginStart(dp(8)); f.addView(b, p); return b;
    }
    private void ancho(LinearLayout c, String s, Runnable r) { LinearLayout f = fila(); f.setPadding(0, dp(10), 0, 0); boton(f, s, tema.alto, Color.WHITE, 1, r); c.addView(f); }
    private void seccion(LinearLayout c, String s) { TextView t = texto(c, 15, tema.ruta, true); t.setText(s); t.setPadding(0, dp(24), 0, dp(4)); }
    private Switch interruptor(LinearLayout c, String s, boolean si) {
        Switch w = new Switch(this); w.setText(s); w.setTextColor(Color.WHITE); w.setTextSize(18); w.setMinHeight(dp(56)); w.setChecked(si); c.addView(w, new LinearLayout.LayoutParams(-1, -2)); return w;
    }
    private void opciones(LinearLayout c, List<String> nombres, int elegida, IntConsumer alElegir) {
        RadioGroup g = new RadioGroup(this); c.addView(g, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < nombres.size(); i++) {
            RadioButton b = new RadioButton(this); b.setId(i + 1); b.setText(nombres.get(i)); b.setTextColor(Color.WHITE); b.setTextSize(17); b.setMinHeight(dp(48)); g.addView(b, new RadioGroup.LayoutParams(-1, -2));
        }
        g.check(elegida + 1); g.setSaveEnabled(false); for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).setSaveEnabled(false);
        g.setOnCheckedChangeListener((v, id) -> { if (id > 0) alElegir.accept(id - 1); });
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    // ---------- Ciclo de vida ----------

    @Override protected void onStart() {
        super.onStart(); mapa.vista.onStart();
        try { Enlace.abrir(this); } catch (IOException e) { /* el icono mostrara el reloj desconectado */ }
    }
    @Override protected void onResume() { super.onResume(); mapa.vista.onResume(); escuchar(); h.post(refresco); }
    @Override protected void onPause() { h.removeCallbacks(refresco); getSystemService(LocationManager.class).removeUpdates(this); mapa.vista.onPause(); super.onPause(); }
    @Override protected void onStop() { Enlace.cerrar(this); mapa.vista.onStop(); super.onStop(); }
    @Override public void onLowMemory() { super.onLowMemory(); mapa.vista.onLowMemory(); }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); mapa.vista.onSaveInstanceState(b); if (config.getVisibility() == View.VISIBLE) { b.putInt(PAGINA, pagina); b.putInt(ABIERTA, paginas[pagina].getScrollY()); } }
    @Override protected void onDestroy() { if (prueba != null) prueba.cerrar(); red.shutdownNow(); h.removeCallbacksAndMessages(null); mapa.vista.onDestroy(); super.onDestroy(); }
}
