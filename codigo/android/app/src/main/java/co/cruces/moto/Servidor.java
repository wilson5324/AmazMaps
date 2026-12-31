package co.cruces.moto;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/** Servidor HTTP minimo, accesible solo desde este mismo telefono (127.0.0.1). */
final class Servidor {
    static final int PUERTO = 27466;
    interface Fuente {
        String posicion(Map<String, String> medidas);
        String mapa(Map<String, String> datos);
        String terminar(Map<String, String> datos);
        String musica(Map<String, String> datos);
    }
    private final Fuente fuente;
    private final ServerSocket socket;
    private final ExecutorService hilos = Executors.newFixedThreadPool(4);

    Servidor(Fuente fuente, int puerto) throws IOException {
        this.fuente = fuente;
        socket = new ServerSocket();
        socket.setReuseAddress(true);
        socket.bind(new java.net.InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), puerto), 16);
        new Thread(this::escuchar, "cruces-http").start();
    }

    int puerto() { return socket.getLocalPort(); }

    private void escuchar() {
        while (!socket.isClosed()) {
            try {
                Socket c = socket.accept();
                hilos.execute(() -> atender(c));
            } catch (IOException | RejectedExecutionException e) { /* al cerrar termina el bucle */ }
        }
    }

    private void atender(Socket c) {
        try (Socket s = c) {
            s.setSoTimeout(3000);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
            String primera = in.readLine();
            if (primera == null) return;
            String l, host = "";
            for (int i = 0; i < 60 && (l = in.readLine()) != null && !l.isEmpty(); i++)
                if (l.regionMatches(true, 0, "host:", 0, 5)) host = l.substring(5).trim();
            String[] p = primera.split(" ");
            // Solo peticiones locales: evita que una pagina web llegue aqui con otro nombre de dominio
            if (!host.equals("127.0.0.1:" + puerto()) && !host.equals("localhost:" + puerto())) { responder(s, 403, "text/plain", new byte[0]); return; }
            if (p.length < 2 || !p[0].equals("GET")) { responder(s, 405, "text/plain", new byte[0]); return; }
            URI u = URI.create(p[1]);
            if ("/pos".equals(u.getPath())) responder(s, 200, "application/json", fuente.posicion(parametros(u.getRawQuery())).getBytes(StandardCharsets.UTF_8));
            else if ("/mapa".equals(u.getPath())) responder(s, 200, "application/json", fuente.mapa(parametros(u.getRawQuery())).getBytes(StandardCharsets.UTF_8));
            else if ("/terminar".equals(u.getPath())) responder(s, 200, "application/json", fuente.terminar(parametros(u.getRawQuery())).getBytes(StandardCharsets.UTF_8));
            else if ("/musica".equals(u.getPath())) responder(s, 200, "application/json", fuente.musica(parametros(u.getRawQuery())).getBytes(StandardCharsets.UTF_8));
            else responder(s, 404, "text/plain", new byte[0]);
        } catch (IOException | RuntimeException e) { /* peticion rota: se descarta */ }
    }

    private static Map<String, String> parametros(String q) {
        Map<String, String> m = new HashMap<>();
        if (q != null) for (String par : q.split("&")) { int i = par.indexOf('='); if (i > 0) m.put(par.substring(0, i), par.substring(i + 1)); }
        return m;
    }

    private static void responder(Socket s, int codigo, String tipo, byte[] cuerpo) throws IOException {
        OutputStream o = s.getOutputStream();
        o.write(("HTTP/1.1 " + codigo + (codigo == 200 ? " OK" : " Error") + "\r\nContent-Type: " + tipo + "\r\nContent-Length: " + cuerpo.length
                + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        o.write(cuerpo); o.flush();
    }

    void cerrar() {
        try { socket.close(); } catch (IOException e) { /* ya cerrado */ }
        hilos.shutdownNow();
    }
}
