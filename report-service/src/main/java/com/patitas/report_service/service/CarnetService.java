package com.patitas.report_service.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.google.zxing.EncodeHintType;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;
import com.google.zxing.qrcode.encoder.QRCode;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import com.patitas.report_service.service.DisenoPdf.Peso;
import com.patitas.report_service.webclient.HistorialClient;
import com.patitas.report_service.webclient.MascotaClient;

import lombok.RequiredArgsConstructor;

/**
 * Carnet de la mascota en PDF (tamaño A5).
 *
 * Páginas:
 * 1. Portada: fondo del color de la especie (gato celeste, perro rosado, otros lila) con su dibujo,
 *    la foto de la mascota en una tarjeta blanca y sus datos: nombre, especie, sexo, dueña(o) y N° de ficha.
 * 2. Datos de la mascota, vacunas y últimas atenciones (puede ocupar más de una página).
 * 3. Contraportada: logo y datos de la veterinaria y un código QR con patitas que lleva
 *    a la encuesta de satisfacción (/calificar) para calificar la atención de 1 a 5 estrellas.
 *
 * Foto: la que subió el dueño; si es una de las fotos de ejemplo (/img/...) se usa la copia
 * de src/main/resources/carnet/fotos; si no hay foto, el dibujo de su especie.
 *
 * El carnet se arma en el momento con los datos actuales y se reenvía el token del usuario:
 * mascota-service solo entrega la mascota a su dueño, al administrador y a la recepcionista.
 */
@Service
@RequiredArgsConstructor
public class CarnetService {

    static final int MAX_ATENCIONES = 8;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private final MascotaClient mascotaClient;
    private final HistorialClient historialClient;

    /**
     * Dirección del sitio (frontend) para el QR. Con "auto" se usa la IP del computador en la red WiFi,
     * así el QR funciona desde un celular conectado a la misma red (el frontend debe iniciarse con
     * "npm run dev", que ya usa --host).
     */
    @Value("${carnet.sitio-url:auto}")
    private String sitioUrl = "auto";

    @Value("${carnet.sitio-puerto:5173}")
    private int sitioPuerto = 5173;

    /** Resultado: nombre sugerido del archivo y los bytes del PDF. */
    public record Carnet(String nombreArchivo, byte[] pdf) {}

    /** Colores y dibujo según la especie. */
    enum Tema {
        GATO("gato", new Color(227, 238, 249)),
        PERRO("perro", new Color(248, 229, 237)),
        OTRO("otro", new Color(238, 231, 249));

        final String dibujo;
        final Color fondo;

        Tema(String dibujo, Color fondo) {
            this.dibujo = dibujo;
            this.fondo = fondo;
        }

        static Tema de(String especie) {
            String e = especie == null ? "" : especie.toLowerCase(Locale.ROOT);
            if (e.contains("gat") || e.contains("felin")) return GATO;
            if (e.contains("perr")) return PERRO;
            return OTRO;
        }
    }

    public Carnet generarCarnet(Long mascotaId, String authHeader) {
        Map<String, Object> mascota = mascotaClient.obtenerMascota(mascotaId, authHeader)
            .orElseThrow(() -> new NegocioException("mascotaId",
                "No encontramos la mascota o no tienes permiso para verla.", HttpStatus.NOT_FOUND));

        List<Map<String, Object>> vacunas = historialClient.listarVacunas(mascotaId, authHeader).orElse(null);
        List<Map<String, Object>> atenciones = historialClient.listarAtenciones(mascotaId, authHeader).orElse(null);

        Tema tema = Tema.de(texto(mascota.get("especie")));
        Image foto = cargarFoto(texto(mascota.get("imagen")));
        if (foto == null) {
            foto = DisenoPdf.recurso("/carnet/especies/" + tema.dibujo + ".png");
        }
        byte[] qr = generarQrPng(urlEncuesta(mascota), 900);
        byte[] pdf = crearPdf(mascota, tema, foto, vacunas, atenciones, qr);
        return new Carnet("carnet-" + slug(valor(mascota, "nombre")) + ".pdf", pdf);
    }

    /** QR de la encuesta para mostrarlo en la ficha de la mascota y escanearlo con el celular. */
    public record QrEncuesta(String url, String imagen) {}

    /**
     * Mismo QR del carnet (con patitas) como imagen PNG en base64, listo para un {@code <img src>}.
     * Solo para quien puede ver la mascota (dueño, admin o recepcionista).
     */
    public QrEncuesta qrEncuesta(Long mascotaId, String authHeader) {
        Map<String, Object> mascota = mascotaClient.obtenerMascota(mascotaId, authHeader)
            .orElseThrow(() -> new NegocioException("mascotaId",
                "No encontramos la mascota o no tienes permiso para verla.", HttpStatus.NOT_FOUND));
        String url = urlEncuesta(mascota);
        String png = Base64.getEncoder().encodeToString(generarQrPng(url, 600));
        return new QrEncuesta(url, "data:image/png;base64," + png);
    }

    /* =========================================================
       DIRECCIÓN DEL QR: encuesta de satisfacción
    ========================================================= */

    /** Dirección a la que lleva el QR: la encuesta de satisfacción con la mascota ya indicada. */
    String urlEncuesta(Map<String, Object> mascota) {
        return sitio() + "/calificar?mascota=" + valor(mascota, "id");
    }

    /** "http://192.168.1.50:5173" (IP del computador en la red) o la dirección fija de application.properties. */
    String sitio() {
        if (sitioUrl != null && !sitioUrl.isBlank() && !"auto".equalsIgnoreCase(sitioUrl.trim())) {
            return sitioUrl.trim().replaceAll("/+$", "");
        }
        String ip = ipDeLaRed();
        return "http://" + (ip == null ? "localhost" : ip) + ":" + sitioPuerto;
    }

    /**
     * IP del computador en la red WiFi o cableada (192.168.x.x, 10.x.x.x o 172.16-31.x.x).
     * Se saltan los adaptadores virtuales (VirtualBox, VMware, Hyper-V, WSL, Docker).
     */
    static String ipDeLaRed() {
        try {
            List<String> candidatas = new ArrayList<>();
            for (NetworkInterface red : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                String nombre = (red.getDisplayName() + " " + red.getName()).toLowerCase(Locale.ROOT);
                if (!red.isUp() || red.isLoopback() || red.isVirtual()
                        || nombre.matches(".*(virtual|vmware|hyper-v|vethernet|wsl|docker|vbox).*")) {
                    continue;
                }
                for (InetAddress direccion : Collections.list(red.getInetAddresses())) {
                    if (direccion instanceof Inet4Address && direccion.isSiteLocalAddress()) {
                        candidatas.add(direccion.getHostAddress());
                    }
                }
            }
            return candidatas.stream()
                .filter(ip -> ip.startsWith("192.168."))
                .findFirst()
                .orElse(candidatas.isEmpty() ? null : candidatas.get(0));
        } catch (Exception e) {
            return null;
        }
    }

    /** "PF-000123": número de ficha a partir del id de la mascota. */
    static String numeroFicha(Object id) {
        try {
            return String.format("PF-%06d", Long.parseLong(String.valueOf(id)));
        } catch (NumberFormatException e) {
            return "PF-" + id;
        }
    }

    /* =========================================================
       CÓDIGO QR CON PATITAS
       Puntos redondeados que se unen entre sí, las tres esquinas con
       una pata adentro y una patita rosada al centro.
       Usa corrección de errores alta (H, hasta 30 %): por eso el
       celular lo lee aunque tenga dibujos.
    ========================================================= */

    private static final Color QR_COLOR = DisenoPdf.MORADO;

    byte[] generarQrPng(String texto, int tamano) {
        try {
            Map<EncodeHintType, Object> opciones = new EnumMap<>(EncodeHintType.class);
            opciones.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            QRCode qr = Encoder.encode(texto, ErrorCorrectionLevel.H, opciones);
            ByteMatrix m = qr.getMatrix();
            int n = m.getWidth();
            int margen = 2;
            double s = (double) tamano / (n + 2 * margen); // tamaño de cada cuadrito

            BufferedImage imagen = new BufferedImage(tamano, tamano, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = imagen.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, tamano, tamano);

                // Puntos: un círculo por cuadrito y un "puente" hacia el vecino de la derecha y de abajo
                g.setColor(QR_COLOR);
                for (int fila = 0; fila < n; fila++) {
                    for (int col = 0; col < n; col++) {
                        if (!oscuro(m, fila, col)) continue;
                        double x = (col + margen) * s;
                        double y = (fila + margen) * s;
                        g.fill(new Ellipse2D.Double(x, y, s, s));
                        if (oscuro(m, fila, col + 1)) g.fill(new Rectangle2D.Double(x + s / 2, y, s, s));
                        if (oscuro(m, fila + 1, col)) g.fill(new Rectangle2D.Double(x, y + s / 2, s, s));
                    }
                }

                // Esquinas: marco redondeado con una pata adentro
                int[][] esquinas = { { 0, 0 }, { 0, n - 7 }, { n - 7, 0 } };
                for (int[] e : esquinas) {
                    double x = (e[1] + margen) * s;
                    double y = (e[0] + margen) * s;
                    g.setColor(QR_COLOR);
                    g.fill(new RoundRectangle2D.Double(x, y, 7 * s, 7 * s, 4.4 * s, 4.4 * s));
                    g.setColor(Color.WHITE);
                    g.fill(new RoundRectangle2D.Double(x + s, y + s, 5 * s, 5 * s, 3 * s, 3 * s));
                    dibujarPataEsquina(g, x + 3.5 * s, y + 3.5 * s, 3.8 * s, QR_COLOR);
                }

                // Centro: círculo blanco con borde rosado y una patita rosada
                double c = tamano / 2.0;
                double r = tamano * 0.11;
                g.setColor(Color.WHITE);
                g.fill(new Ellipse2D.Double(c - r, c - r, 2 * r, 2 * r));
                g.setColor(DisenoPdf.ROSA);
                g.setStroke(new java.awt.BasicStroke((float) (r * 0.09)));
                g.draw(new Ellipse2D.Double(c - r, c - r, 2 * r, 2 * r));
                dibujarPata(g, c, c, r * 1.25, DisenoPdf.ROSA);
            } finally {
                g.dispose();
            }

            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(imagen, "png", png);
            return png.toByteArray();
        } catch (Exception e) {
            throw new NegocioException("qr", "No se pudo generar el código QR.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /** true si el cuadrito es oscuro y no pertenece a una de las tres esquinas (esas se dibujan aparte). */
    private static boolean oscuro(ByteMatrix m, int fila, int col) {
        int n = m.getWidth();
        if (fila < 0 || col < 0 || fila >= n || col >= n) return false;
        boolean esquina = (fila < 7 && col < 7) || (fila < 7 && col >= n - 7) || (fila >= n - 7 && col < 7);
        return !esquina && m.get(col, fila) == 1;
    }

    /**
     * Pata de las esquinas: los cuatro dedos se ven separados (forma de pata), pero tocan la
     * almohadilla para que el centro siga siendo un bloque oscuro que el celular reconoce.
     */
    private static void dibujarPataEsquina(Graphics2D g, double cx, double cy, double d, Color color) {
        g.setColor(color);
        elipse(g, cx, cy + 0.12 * d, 0.41 * d, 0.31 * d);
        double r = 0.15 * d;
        for (int lado : new int[] { -1, 1 }) {
            elipse(g, cx + lado * 0.34 * d, cy - 0.16 * d, r, r * 1.15);
            elipse(g, cx + lado * 0.125 * d, cy - 0.36 * d, r, r * 1.15);
        }
    }

    /** Patita clásica: almohadilla y cuatro dedos separados. */
    private static void dibujarPata(Graphics2D g, double cx, double cy, double d, Color color) {
        g.setColor(color);
        elipse(g, cx, cy + 0.20 * d, 0.33 * d, 0.26 * d);
        double[][] dedos = { { -0.37, -0.10 }, { -0.15, -0.32 }, { 0.15, -0.32 }, { 0.37, -0.10 } };
        for (double[] dedo : dedos) {
            elipse(g, cx + dedo[0] * d, cy + dedo[1] * d, 0.135 * d, 0.165 * d);
        }
    }

    private static void elipse(Graphics2D g, double cx, double cy, double rx, double ry) {
        g.fill(new Ellipse2D.Double(cx - rx, cy - ry, 2 * rx, 2 * ry));
    }

    /* =========================================================
       FOTO DE LA MASCOTA
    ========================================================= */

    /**
     * La foto puede venir como:
     * - data URL (la subió el dueño desde el sitio)
     * - "/img/golden.jpg": foto de ejemplo; se usa la copia de resources/carnet/fotos o se pide al frontend
     * - URL completa (http...)
     * Devuelve null si no hay foto o no se pudo leer (entonces se usa el dibujo de la especie).
     */
    Image cargarFoto(String imagen) {
        try {
            if (imagen == null || imagen.isBlank()) {
                return null;
            }
            if (imagen.startsWith("data:image")) {
                return comoImagen(Base64.getDecoder().decode(imagen.substring(imagen.indexOf(',') + 1)));
            }
            if (imagen.startsWith("/img/")) {
                byte[] copia = DisenoPdf.bytesRecurso("/carnet/fotos/" + imagen.substring(5));
                if (copia != null) {
                    return comoImagen(copia);
                }
                for (String base : new String[] { "http://127.0.0.1:" + sitioPuerto, sitio() }) {
                    Image descargada = descargar(base + imagen);
                    if (descargada != null) {
                        return descargada;
                    }
                }
                return null;
            }
            return imagen.startsWith("http") ? descargar(imagen) : null;
        } catch (Exception e) {
            return null;
        }
    }

    private Image descargar(String url) {
        try {
            HttpClient cliente = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
            HttpResponse<byte[]> respuesta = cliente.send(
                HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(4)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
            if (respuesta.statusCode() != 200 || respuesta.body().length == 0) {
                return null;
            }
            return comoImagen(respuesta.body());
        } catch (Exception e) {
            return null;
        }
    }

    /** Convierte bytes en imagen del PDF; si el formato no es JPG/PNG/GIF se pasa a PNG con ImageIO. */
    private static Image comoImagen(byte[] bytes) {
        try {
            return Image.getInstance(bytes);
        } catch (Exception formatoNoSoportado) {
            try {
                BufferedImage leida = ImageIO.read(new ByteArrayInputStream(bytes));
                if (leida == null) {
                    return null;
                }
                ByteArrayOutputStream png = new ByteArrayOutputStream();
                ImageIO.write(leida, "png", png);
                return Image.getInstance(png.toByteArray());
            } catch (Exception e) {
                return null;
            }
        }
    }

    /* =========================================================
       PDF
    ========================================================= */

    /** Pie de página de las páginas interiores (no en la portada ni en la contraportada). */
    private static final class PiePagina extends PdfPageEventHelper {
        private final String nombre;
        private final Image logo = DisenoPdf.logo();
        private boolean activo;

        PiePagina(String nombre) {
            this.nombre = nombre;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            if (!activo) {
                return;
            }
            PdfContentByte cb = writer.getDirectContent();
            float ancho = document.getPageSize().getWidth();
            float alto = document.getPageSize().getHeight();
            cb.saveState();
            cb.setColorFill(DisenoPdf.ROSA);
            cb.rectangle(0, alto - 8, ancho, 8);
            cb.fill();
            cb.restoreState();
            // Logo pequeño arriba a la derecha de las páginas interiores
            if (logo != null) {
                try {
                    logo.scaleToFit(70, 28);
                    logo.setAbsolutePosition(ancho - 24 - logo.getScaledWidth(), alto - 16 - logo.getScaledHeight());
                    cb.addImage(logo);
                } catch (Exception e) {
                    // Si el logo falla, la página sigue sin él
                }
            }
            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
                new Phrase(DisenoPdf.MARCA + " · Carnet de " + nombre + " · página " + writer.getPageNumber(),
                    DisenoPdf.poppins(7.5f, Peso.REGULAR, DisenoPdf.GRIS)),
                ancho / 2, 22, 0);
        }
    }

    private byte[] crearPdf(Map<String, Object> mascota, Tema tema, Image foto, List<Map<String, Object>> vacunas,
                            List<Map<String, Object>> atenciones, byte[] qrPng) {
        try {
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            Document doc = new Document(PageSize.A5, 34, 34, 52, 46);
            PdfWriter writer = PdfWriter.getInstance(doc, salida);
            PiePagina pie = new PiePagina(valor(mascota, "nombre"));
            writer.setPageEvent(pie);
            doc.open();

            // El dibujo de la especie se carga una vez y se usa en portada y contraportada (el PDF lo guarda una sola vez)
            Image dibujo = DisenoPdf.recurso("/carnet/especies/" + tema.dibujo + ".png");
            portada(writer, doc, mascota, tema, dibujo, foto);

            writer.setPageEmpty(false);
            doc.newPage();
            pie.activo = true;   // el pie se dibuja al terminar cada página interior
            paginasDeDetalle(doc, mascota, vacunas, atenciones);
            doc.newPage();
            pie.activo = false;
            contraportada(writer, doc, tema, dibujo, qrPng);

            doc.close();
            return salida.toByteArray();
        } catch (NegocioException e) {
            throw e;
        } catch (Exception e) {
            throw new NegocioException("carnet", "No se pudo generar el carnet en PDF.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /** Fondo de color, dibujo grande y suave de la especie, y logo arriba a la izquierda. */
    private void fondoConDibujo(PdfWriter writer, Document doc, Tema tema, Image dibujo, float centroDibujoY)
            throws Exception {
        float ancho = doc.getPageSize().getWidth();
        float alto = doc.getPageSize().getHeight();
        PdfContentByte debajo = writer.getDirectContentUnder();
        DisenoPdf.fondo(debajo, ancho, alto, tema.fondo);

        if (dibujo != null) {
            dibujo.scaleToFit(380, 380);
            dibujo.setAbsolutePosition(ancho / 2 - dibujo.getScaledWidth() / 2, centroDibujoY - dibujo.getScaledHeight() / 2);
            DisenoPdf.imagenTransparente(debajo, dibujo, 0.55f);
        }

        Image logo = DisenoPdf.logo();
        if (logo != null) {
            logo.scaleToFit(118, 46);
            logo.setAbsolutePosition(26, alto - 22 - logo.getScaledHeight());
            writer.getDirectContent().addImage(logo);
        }
    }

    private static void texto(PdfContentByte cb, String texto, Font fuente, int alineacion, float x, float y) {
        ColumnText.showTextAligned(cb, alineacion, new Phrase(texto, fuente), x, y, 0);
    }

    /* ---------- Página 1: portada ---------- */

    private void portada(PdfWriter writer, Document doc, Map<String, Object> mascota, Tema tema, Image dibujo, Image foto)
            throws Exception {
        float ancho = doc.getPageSize().getWidth();
        float alto = doc.getPageSize().getHeight();
        float centro = ancho / 2;
        PdfContentByte cb = writer.getDirectContent();

        fondoConDibujo(writer, doc, tema, dibujo, 312);
        texto(cb, "Carnet de Mascota", DisenoPdf.poppins(20, Peso.BOLD, DisenoPdf.TEXTO_OSCURO),
            Element.ALIGN_CENTER, 288, alto - 46);
        texto(cb, DisenoPdf.CLINICA + " · Rancagua", DisenoPdf.poppins(8.5f, Peso.REGULAR, DisenoPdf.GRIS),
            Element.ALIGN_CENTER, 288, alto - 60);

        // Tarjeta blanca con la foto en círculo
        float tarjetaAncho = 236;
        DisenoPdf.tarjetaConSombra(cb, centro - tarjetaAncho / 2, 262, tarjetaAncho, 220, 24);
        float radio = 104; // foto grande: casi todo el alto de la tarjeta
        float cy = 372;
        cb.saveState();
        cb.setColorFill(DisenoPdf.BLANCO);
        cb.circle(centro, cy, radio);
        cb.fill();
        cb.restoreState();
        if (foto != null) {
            // La foto cubre todo el círculo (se recorta lo que sobra)
            float escala = Math.max(2 * radio / foto.getWidth(), 2 * radio / foto.getHeight());
            float fw = foto.getWidth() * escala;
            float fh = foto.getHeight() * escala;
            foto.scaleAbsolute(fw, fh);
            foto.setAbsolutePosition(centro - fw / 2, cy - fh / 2);
            cb.saveState();
            cb.circle(centro, cy, radio);
            cb.clip();
            cb.newPath();
            cb.addImage(foto);
            cb.restoreState();
        }

        // Tarjeta blanca con los datos
        DisenoPdf.tarjetaConSombra(cb, 24, 37, ancho - 48, 172, 24);
        String nombre = valor(mascota, "nombre");
        texto(cb, nombre, DisenoPdf.ajustada(nombre, 21, Peso.BOLD, DisenoPdf.TEXTO_OSCURO, ancho - 90),
            Element.ALIGN_CENTER, centro, 172);
        String[][] datos = {
            { "Especie", valor(mascota, "especie") },
            { "Sexo", valor(mascota, "sexo") },
            { "Dueña(o)", valor(mascota, "nombreDueno") },
            { "N° de ficha", numeroFicha(mascota.get("id")) },
        };
        float y = 142;
        for (String[] d : datos) {
            texto(cb, d[0], DisenoPdf.poppins(9.5f, Peso.MEDIUM, DisenoPdf.MORADO_MEDIO), Element.ALIGN_LEFT, 60, y);
            texto(cb, d[1], DisenoPdf.ajustada(d[1], 10.5f, Peso.REGULAR, DisenoPdf.TEXTO_OSCURO, ancho - 152 - 40),
                Element.ALIGN_LEFT, 152, y);
            y -= 28;
        }
    }

    /* ---------- Páginas interiores: datos, vacunas y atenciones ---------- */

    private void paginasDeDetalle(Document doc, Map<String, Object> mascota,
                                  List<Map<String, Object>> vacunas, List<Map<String, Object>> atenciones)
            throws Exception {
        Font titulo = DisenoPdf.poppins(14, Peso.BOLD, DisenoPdf.MORADO);
        Font normal = DisenoPdf.poppins(9, Peso.REGULAR, Color.BLACK);
        Font chica = DisenoPdf.poppins(8, Peso.REGULAR, DisenoPdf.GRIS);

        doc.add(seccion("Datos de " + valor(mascota, "nombre"), titulo));
        PdfPTable datos = new PdfPTable(new float[] { 1.3f, 2.7f });
        datos.setWidthPercentage(100);
        filaDato(datos, "Especie", valor(mascota, "especie"));
        filaDato(datos, "Raza", valor(mascota, "raza"));
        filaDato(datos, "Sexo", valor(mascota, "sexo"));
        filaDato(datos, "Edad", valor(mascota, "edad"));
        filaDato(datos, "Peso", valor(mascota, "peso"));
        filaDato(datos, "Estado de salud", estadoMascota(texto(mascota.get("estado"))));
        filaDato(datos, "N° de ficha", numeroFicha(mascota.get("id")));
        doc.add(datos);

        String descripcion = texto(mascota.get("descripcion"));
        if (!descripcion.isEmpty()) {
            Paragraph p = new Paragraph(descripcion, normal);
            p.setSpacingBefore(8);
            doc.add(p);
        }

        doc.add(seccion("Dueña(o)", titulo));
        PdfPTable dueno = new PdfPTable(new float[] { 1.3f, 2.7f });
        dueno.setWidthPercentage(100);
        filaDato(dueno, "Nombre", valor(mascota, "nombreDueno"));
        filaDato(dueno, "Correo", valor(mascota, "correoDueno"));
        doc.add(dueno);

        // Vacunas
        doc.add(seccion("Vacunas", titulo));
        if (vacunas == null) {
            doc.add(new Paragraph("No se pudieron cargar las vacunas (historial-service no disponible).", chica));
        } else if (vacunas.isEmpty()) {
            doc.add(new Paragraph("Sin vacunas registradas.", chica));
        } else {
            PdfPTable tabla = tablaConEncabezado(new float[] { 2.2f, 1.3f, 1.5f, 1.1f },
                "Vacuna", "Fecha", "Próximo refuerzo", "Estado");
            for (Map<String, Object> v : vacunas) {
                tabla.addCell(celda(valor(v, "vacuna"), normal));
                tabla.addCell(celda(fecha(v.get("fecha")), normal));
                tabla.addCell(celda(fecha(v.get("proximoRefuerzo")), normal));
                tabla.addCell(celda(estadoVacuna(texto(v.get("estado"))), normal));
            }
            doc.add(tabla);
        }

        // Últimas atenciones
        doc.add(seccion("Últimas atenciones", titulo));
        if (atenciones == null) {
            doc.add(new Paragraph("No se pudieron cargar las atenciones (historial-service no disponible).", chica));
        } else if (atenciones.isEmpty()) {
            doc.add(new Paragraph("Sin atenciones registradas.", chica));
        } else {
            PdfPTable tabla = tablaConEncabezado(new float[] { 1.2f, 1.8f, 2f, 1.5f },
                "Fecha", "Motivo", "Diagnóstico", "Veterinario");
            atenciones.stream()
                .sorted((a, b) -> texto(b.get("fecha")).compareTo(texto(a.get("fecha"))))
                .limit(MAX_ATENCIONES)
                .forEach(a -> {
                    tabla.addCell(celda(fecha(a.get("fecha")), normal));
                    tabla.addCell(celda(valor(a, "motivo"), normal));
                    tabla.addCell(celda(valor(a, "diagnostico"), normal));
                    tabla.addCell(celda(valor(a, "veterinario"), normal));
                });
            doc.add(tabla);
            if (atenciones.size() > MAX_ATENCIONES) {
                doc.add(new Paragraph("Se muestran las " + MAX_ATENCIONES + " más recientes. "
                    + "El historial completo está en la ficha de la mascota en el sitio.", chica));
            }
        }

        Paragraph emitido = new Paragraph("Emitido el " + LocalDate.now().format(FECHA)
            + " con los datos registrados en la clínica a esa fecha.", chica);
        emitido.setSpacingBefore(14);
        doc.add(emitido);
    }

    /* ---------- Última página: contraportada con el QR ---------- */

    private void contraportada(PdfWriter writer, Document doc, Tema tema, Image dibujo, byte[] qrPng) throws Exception {
        float ancho = doc.getPageSize().getWidth();
        float alto = doc.getPageSize().getHeight();
        float centro = ancho / 2;
        PdfContentByte cb = writer.getDirectContent();

        fondoConDibujo(writer, doc, tema, dibujo, 300);
        Font tituloFuente = DisenoPdf.poppins(18, Peso.BOLD, DisenoPdf.TEXTO_OSCURO);
        texto(cb, "Veterinaria San", tituloFuente, Element.ALIGN_CENTER, 288, alto - 42);
        texto(cb, "Marcos", tituloFuente, Element.ALIGN_CENTER, 288, alto - 63);

        // QR sobre una tarjeta blanca
        float lado = 222;
        DisenoPdf.tarjetaConSombra(cb, centro - lado / 2, 203, lado, lado, 24);
        Image qr = Image.getInstance(qrPng);
        qr.scaleAbsolute(190, 190);
        qr.setAbsolutePosition(centro - 95, 219);
        cb.addImage(qr);

        texto(cb, "Escanea para calificar", DisenoPdf.poppins(11.5f, Peso.BOLD, DisenoPdf.TEXTO_OSCURO),
            Element.ALIGN_CENTER, centro, 184);
        texto(cb, "Cuéntanos cómo te atendimos, de 1 a 5 estrellas",
            DisenoPdf.poppins(8.5f, Peso.REGULAR, DisenoPdf.GRIS), Element.ALIGN_CENTER, centro, 170);

        String[] lineas = { DisenoPdf.DIRECCION, "Teléfono: " + DisenoPdf.TELEFONO, DisenoPdf.CORREO, DisenoPdf.HORARIO };
        float y = 92;
        for (String linea : lineas) {
            texto(cb, linea, DisenoPdf.poppins(9.5f, Peso.REGULAR, DisenoPdf.GRIS), Element.ALIGN_CENTER, centro, y);
            y -= 15;
        }
    }

    /* ---------- Ayudas de formato ---------- */

    private static Paragraph seccion(String texto, Font fuente) {
        Paragraph p = new Paragraph(texto, fuente);
        p.setSpacingBefore(14);
        p.setSpacingAfter(6);
        return p;
    }

    private static PdfPTable tablaConEncabezado(float[] anchos, String... columnas) {
        PdfPTable tabla = new PdfPTable(anchos);
        tabla.setWidthPercentage(100);
        tabla.setHeaderRows(1);
        for (String h : columnas) {
            PdfPCell c = new PdfPCell(new Phrase(h, DisenoPdf.poppins(8.5f, Peso.BOLD, DisenoPdf.BLANCO)));
            c.setBackgroundColor(DisenoPdf.MORADO_MEDIO);
            c.setBorderColor(DisenoPdf.MORADO_MEDIO);
            c.setPadding(5);
            tabla.addCell(c);
        }
        return tabla;
    }

    private static void filaDato(PdfPTable t, String etiqueta, String valor) {
        PdfPCell a = new PdfPCell(new Phrase(etiqueta, DisenoPdf.poppins(9, Peso.MEDIUM, DisenoPdf.MORADO_MEDIO)));
        PdfPCell b = new PdfPCell(new Phrase(valor, DisenoPdf.poppins(9.5f, Peso.REGULAR, Color.BLACK)));
        for (PdfPCell c : new PdfPCell[] { a, b }) {
            c.setBorder(Rectangle.BOTTOM);
            c.setBorderColor(DisenoPdf.LILA_CLARO);
            c.setPaddingTop(4);
            c.setPaddingBottom(6);
        }
        t.addCell(a);
        t.addCell(b);
    }

    private static PdfPCell celda(String texto, Font f) {
        PdfPCell c = new PdfPCell(new Phrase(texto, f));
        c.setLeading(0, 1.3f); // Interlineado cómodo cuando el texto ocupa dos líneas
        c.setPadding(4);
        c.setBorderColor(DisenoPdf.LILA_CLARO);
        return c;
    }

    private static String texto(Object valor) {
        return valor == null ? "" : valor.toString().trim();
    }

    private static String valor(Map<String, Object> mapa, String clave) {
        Object v = mapa.get(clave);
        return v == null || v.toString().isBlank() ? "—" : v.toString();
    }

    /** "2026-03-10" -> "10-03-2026". Si viene otro formato se deja igual. */
    static String fecha(Object valor) {
        if (valor == null || valor.toString().isBlank()) {
            return "—";
        }
        try {
            return LocalDate.parse(valor.toString().substring(0, 10)).format(FECHA);
        } catch (Exception e) {
            return valor.toString();
        }
    }

    private static String estadoVacuna(String estado) {
        return switch (estado) {
            case "al-dia" -> "Al día";
            case "proxima" -> "Próxima";
            case "atrasada" -> "Atrasada";
            case "" -> "—";
            default -> estado;
        };
    }

    private static String estadoMascota(String estado) {
        return switch (estado) {
            case "al-dia" -> "Al día";
            case "tratamiento" -> "En tratamiento";
            case "pendiente" -> "Controles pendientes";
            case "" -> "—";
            default -> estado;
        };
    }

    /** "Ñuño Pérez" -> "nuno-perez" (nombre de archivo sin tildes ni espacios). */
    static String slug(String texto) {
        String sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String limpio = sinTildes.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return limpio.isEmpty() ? "mascota" : limpio;
    }
}
