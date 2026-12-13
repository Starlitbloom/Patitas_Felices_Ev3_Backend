package com.patitas.report_service.service;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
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
import com.patitas.report_service.webclient.HistorialClient;
import com.patitas.report_service.webclient.MascotaClient;

import lombok.RequiredArgsConstructor;

/**
 * Carnet de la mascota en PDF (tamaño A5, como una libreta).
 *
 * Páginas:
 * 1. Portada: "Carnet de Mascota", foto, nombre, especie, sexo, dueña(o) y N° de ficha.
 * 2. Datos de la mascota, vacunas y últimas atenciones (puede ocupar más de una página).
 * 3. Contraportada: logo y datos de la veterinaria, y un código QR con una pata al centro
 *    que lleva a la ficha de la mascota en el sitio.
 *
 * - Se arma en el momento con los datos actuales de mascota-service e historial-service,
 *   así siempre sale actualizado.
 * - Se reenvía el token del usuario: mascota-service solo entrega la mascota a su dueño,
 *   al administrador y a la recepcionista (si no, responde 404 y el carnet no se genera).
 * - Si historial-service está apagado, el carnet se genera igual, avisando que no se pudo cargar.
 */
@Service
@RequiredArgsConstructor
public class CarnetService {

    static final int MAX_ATENCIONES = 8;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private final MascotaClient mascotaClient;
    private final HistorialClient historialClient;

    /** Dirección del sitio: el QR lleva a {sitio}/mascotas/{id}. Se cambia en application.properties. */
    @Value("${carnet.sitio-url:http://localhost:5173}")
    private String sitioUrl = "http://localhost:5173";

    /** Resultado: nombre sugerido del archivo y los bytes del PDF. */
    public record Carnet(String nombreArchivo, byte[] pdf) {}

    public Carnet generarCarnet(Long mascotaId, String authHeader) {
        Map<String, Object> mascota = mascotaClient.obtenerMascota(mascotaId, authHeader)
            .orElseThrow(() -> new NegocioException("mascotaId",
                "No encontramos la mascota o no tienes permiso para verla.", HttpStatus.NOT_FOUND));

        List<Map<String, Object>> vacunas = historialClient.listarVacunas(mascotaId, authHeader).orElse(null);
        List<Map<String, Object>> atenciones = historialClient.listarAtenciones(mascotaId, authHeader).orElse(null);

        byte[] qr = generarQrPng(urlQr(mascota), 600);
        byte[] pdf = crearPdf(mascota, vacunas, atenciones, qr, cargarFoto(texto(mascota.get("imagen"))));
        return new Carnet("carnet-" + slug(valor(mascota, "nombre")) + ".pdf", pdf);
    }

    /** Dirección a la que lleva el QR: la ficha de la mascota en el sitio. */
    String urlQr(Map<String, Object> mascota) {
        String base = sitioUrl == null ? "" : sitioUrl.replaceAll("/+$", "");
        return base + "/mascotas/" + valor(mascota, "id");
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
       CÓDIGO QR CON UNA PATA AL CENTRO
    ========================================================= */

    /**
     * Dibuja el QR en morado con un círculo blanco y una pata rosada al centro.
     * Usa corrección de errores alta (H, hasta 30 %), por eso se puede tapar el centro
     * y el celular igual lo lee.
     */
    byte[] generarQrPng(String texto, int tamano) {
        try {
            Map<EncodeHintType, Object> opciones = new EnumMap<>(EncodeHintType.class);
            opciones.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            opciones.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.H);
            opciones.put(EncodeHintType.MARGIN, 2);
            BitMatrix matriz = new QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, tamano, tamano, opciones);

            int ancho = matriz.getWidth();
            int alto = matriz.getHeight();
            int morado = DisenoPdf.MORADO.getRGB();
            BufferedImage imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
            for (int x = 0; x < ancho; x++) {
                for (int y = 0; y < alto; y++) {
                    imagen.setRGB(x, y, matriz.get(x, y) ? morado : 0xFFFFFF);
                }
            }
            dibujarPata(imagen);

            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(imagen, "png", png);
            return png.toByteArray();
        } catch (Exception e) {
            throw new NegocioException("qr", "No se pudo generar el código QR.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /** Círculo blanco con borde rosado y una pata (almohadilla + 4 dedos) al centro del QR. */
    private static void dibujarPata(BufferedImage imagen) {
        Graphics2D g = imagen.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            double c = imagen.getWidth() / 2.0;
            double r = imagen.getWidth() * 0.14;

            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(c - r, c - r, 2 * r, 2 * r));
            g.setColor(DisenoPdf.ROSA);
            g.setStroke(new BasicStroke((float) (r * 0.08)));
            g.draw(new Ellipse2D.Double(c - r, c - r, 2 * r, 2 * r));

            // Almohadilla
            double anchoPad = r * 0.95;
            double altoPad = r * 0.78;
            double yPad = c + r * 0.28;
            g.fill(new Ellipse2D.Double(c - anchoPad / 2, yPad - altoPad / 2, anchoPad, altoPad));

            // Dedos
            double[][] dedos = { { -62, 0.62 }, { -22, 0.66 }, { 22, 0.66 }, { 62, 0.62 } };
            double radioDedo = r * 0.19;
            for (double[] d : dedos) {
                double angulo = Math.toRadians(d[0] - 90);
                double x = c + Math.cos(angulo) * r * d[1];
                double y = c + r * 0.05 + Math.sin(angulo) * r * d[1];
                g.fill(new Ellipse2D.Double(x - radioDedo, y - radioDedo, 2 * radioDedo, 2 * radioDedo));
            }
        } finally {
            g.dispose();
        }
    }

    /* =========================================================
       FOTO DE LA MASCOTA
    ========================================================= */

    /**
     * La foto puede venir como data URL (subida desde el sitio), como URL completa
     * o como ruta del sitio ("/img/golden.jpg"), que se descarga desde el frontend.
     * Si no se puede obtener, la portada muestra una pata en su lugar.
     */
    Image cargarFoto(String imagen) {
        try {
            if (imagen.isEmpty()) {
                return null;
            }
            if (imagen.startsWith("data:image")) {
                String base64 = imagen.substring(imagen.indexOf(',') + 1);
                return Image.getInstance(Base64.getDecoder().decode(base64));
            }
            String url = imagen.startsWith("http") ? imagen : sitioUrl.replaceAll("/+$", "") + imagen;
            HttpClient cliente = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
            HttpResponse<byte[]> respuesta = cliente.send(
                HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
            if (respuesta.statusCode() != 200 || respuesta.body().length == 0) {
                return null;
            }
            byte[] bytes = respuesta.body();
            try {
                return Image.getInstance(bytes);
            } catch (Exception formatoNoSoportado) {
                // Ej: .webp o .jfif: se convierte a PNG con ImageIO si se puede leer
                BufferedImage leida = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
                if (leida == null) {
                    return null;
                }
                ByteArrayOutputStream png = new ByteArrayOutputStream();
                ImageIO.write(leida, "png", png);
                return Image.getInstance(png.toByteArray());
            }
        } catch (Exception e) {
            return null;
        }
    }

    /* =========================================================
       PDF
    ========================================================= */

    /** Pie de página de las páginas interiores (no en la portada ni en la contraportada). */
    private static final class PiePagina extends PdfPageEventHelper {
        private final String nombre;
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
            cb.saveState();
            cb.setColorFill(DisenoPdf.ROSA);
            cb.rectangle(0, document.getPageSize().getHeight() - 8, ancho, 8);
            cb.fill();
            cb.restoreState();
            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
                new Phrase(DisenoPdf.MARCA + " · Carnet de " + nombre + " · página " + writer.getPageNumber(),
                    DisenoPdf.fuente(8, Font.NORMAL, DisenoPdf.GRIS)),
                ancho / 2, 22, 0);
        }
    }

    private byte[] crearPdf(Map<String, Object> mascota, List<Map<String, Object>> vacunas,
                            List<Map<String, Object>> atenciones, byte[] qrPng, Image foto) {
        try {
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            Document doc = new Document(PageSize.A5, 34, 34, 40, 46);
            PdfWriter writer = PdfWriter.getInstance(doc, salida);
            PiePagina pie = new PiePagina(valor(mascota, "nombre"));
            writer.setPageEvent(pie);
            doc.open();

            portada(writer, doc, mascota, foto);

            writer.setPageEmpty(false);
            doc.newPage();
            pie.activo = true;   // el pie se dibuja al terminar cada página interior
            paginasDeDetalle(doc, mascota, vacunas, atenciones);
            doc.newPage();
            pie.activo = false;
            contraportada(writer, doc, mascota, qrPng);

            doc.close();
            return salida.toByteArray();
        } catch (NegocioException e) {
            throw e;
        } catch (Exception e) {
            throw new NegocioException("carnet", "No se pudo generar el carnet en PDF.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /* ---------- Página 1: portada ---------- */

    private void portada(PdfWriter writer, Document doc, Map<String, Object> mascota, Image foto) throws Exception {
        float ancho = doc.getPageSize().getWidth();
        float alto = doc.getPageSize().getHeight();
        float centro = ancho / 2;
        PdfContentByte fondo = writer.getDirectContentUnder();
        PdfContentByte cb = writer.getDirectContent();

        DisenoPdf.fondo(fondo, ancho, alto, DisenoPdf.ROSA_CLARO);
        DisenoPdf.tarjeta(fondo, 0, alto - 150, ancho, 150, 0, DisenoPdf.LILA_CLARO);

        Image logo = DisenoPdf.logo();
        if (logo != null) {
            logo.scaleToFit(130, 52);
            logo.setAbsolutePosition(centro - logo.getScaledWidth() / 2, alto - 72);
            cb.addImage(logo);
        }
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
            new Phrase("Carnet de Mascota", DisenoPdf.fuente(26, Font.BOLD, DisenoPdf.MORADO)), centro, alto - 112, 0);
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
            new Phrase(DisenoPdf.CLINICA + " · Rancagua", DisenoPdf.fuente(10, Font.NORMAL, DisenoPdf.GRIS)),
            centro, alto - 130, 0);

        // Foto en un círculo con borde blanco
        float radio = 78;
        float cy = alto - 245;
        if (foto != null) {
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
        } else {
            cb.saveState();
            cb.setColorFill(DisenoPdf.LILA_CLARO);
            cb.circle(centro, cy, radio);
            cb.fill();
            cb.restoreState();
            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
                new Phrase("Sin foto", DisenoPdf.fuente(11, Font.ITALIC, DisenoPdf.GRIS)), centro, cy - 4, 0);
        }
        cb.saveState();
        cb.setColorStroke(DisenoPdf.BLANCO);
        cb.setLineWidth(5);
        cb.circle(centro, cy, radio);
        cb.stroke();
        cb.setColorStroke(DisenoPdf.ROSA);
        cb.setLineWidth(1.5f);
        cb.circle(centro, cy, radio + 4);
        cb.stroke();
        cb.restoreState();

        // Nombre
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
            new Phrase(valor(mascota, "nombre"), DisenoPdf.fuente(24, Font.BOLD, DisenoPdf.MORADO)),
            centro, cy - radio - 34, 0);

        // Tarjeta blanca con los datos principales
        float tarjetaAlto = 120;
        float tarjetaY = 52;
        DisenoPdf.tarjeta(cb, 40, tarjetaY, ancho - 80, tarjetaAlto, 14, DisenoPdf.BLANCO);
        String[][] datos = {
            { "Especie", valor(mascota, "especie") },
            { "Sexo", valor(mascota, "sexo") },
            { "Dueña(o)", valor(mascota, "nombreDueno") },
            { "N° de ficha", numeroFicha(mascota.get("id")) },
        };
        float y = tarjetaY + tarjetaAlto - 26;
        for (String[] d : datos) {
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
                new Phrase(d[0], DisenoPdf.fuente(10, Font.BOLD, DisenoPdf.MORADO_MEDIO)), 58, y, 0);
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT,
                new Phrase(d[1], DisenoPdf.fuente(11, Font.NORMAL, Color.BLACK)), 150, y, 0);
            y -= 25;
        }
    }

    /* ---------- Páginas interiores: datos, vacunas y atenciones ---------- */

    private void paginasDeDetalle(Document doc, Map<String, Object> mascota,
                                  List<Map<String, Object>> vacunas, List<Map<String, Object>> atenciones)
            throws Exception {
        Font titulo = DisenoPdf.fuente(15, Font.BOLD, DisenoPdf.MORADO);
        Font normal = DisenoPdf.fuente(10, Font.NORMAL, Color.BLACK);
        Font chica = DisenoPdf.fuente(9, Font.NORMAL, DisenoPdf.GRIS);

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

    /* ---------- Última página: contraportada ---------- */

    private void contraportada(PdfWriter writer, Document doc, Map<String, Object> mascota, byte[] qrPng)
            throws Exception {
        float ancho = doc.getPageSize().getWidth();
        float alto = doc.getPageSize().getHeight();
        float centro = ancho / 2;
        PdfContentByte cb = writer.getDirectContent();

        DisenoPdf.fondo(writer.getDirectContentUnder(), ancho, alto, DisenoPdf.LILA_CLARO);

        Image logo = DisenoPdf.logo();
        float y = alto - 60;
        if (logo != null) {
            logo.scaleToFit(220, 90);
            logo.setAbsolutePosition(centro - logo.getScaledWidth() / 2, alto - 40 - logo.getScaledHeight());
            cb.addImage(logo);
            y = alto - 60 - logo.getScaledHeight();
        }
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
            new Phrase(DisenoPdf.CLINICA, DisenoPdf.fuente(18, Font.BOLD, DisenoPdf.MORADO)), centro, y, 0);
        String[] lineas = { DisenoPdf.DIRECCION, "Teléfono: " + DisenoPdf.TELEFONO, DisenoPdf.CORREO, DisenoPdf.HORARIO };
        y -= 22;
        for (String linea : lineas) {
            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
                new Phrase(linea, DisenoPdf.fuente(10, Font.NORMAL, DisenoPdf.GRIS)), centro, y, 0);
            y -= 15;
        }

        // QR sobre una tarjeta blanca
        float lado = 170;
        float qrY = 95;
        DisenoPdf.tarjeta(cb, centro - lado / 2 - 14, qrY - 14, lado + 28, lado + 28, 16, DisenoPdf.BLANCO);
        Image qr = Image.getInstance(qrPng);
        qr.scaleAbsolute(lado, lado);
        qr.setAbsolutePosition(centro - lado / 2, qrY);
        cb.addImage(qr);

        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
            new Phrase("Escanea para ver la ficha de " + valor(mascota, "nombre"),
                DisenoPdf.fuente(10, Font.BOLD, DisenoPdf.MORADO)), centro, qrY - 32, 0);
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
            new Phrase(urlQr(mascota), DisenoPdf.fuente(8, Font.NORMAL, DisenoPdf.GRIS)), centro, qrY - 46, 0);
        ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
            new Phrase("Cuidamos la salud y el bienestar de tu mascota con cariño",
                DisenoPdf.fuente(9, Font.ITALIC, DisenoPdf.ROSA)), centro, 28, 0);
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
            PdfPCell c = new PdfPCell(new Phrase(h, DisenoPdf.fuente(9, Font.BOLD, DisenoPdf.BLANCO)));
            c.setBackgroundColor(DisenoPdf.MORADO_MEDIO);
            c.setBorderColor(DisenoPdf.MORADO_MEDIO);
            c.setPadding(5);
            tabla.addCell(c);
        }
        return tabla;
    }

    private static void filaDato(PdfPTable t, String etiqueta, String valor) {
        PdfPCell a = new PdfPCell(new Phrase(etiqueta, DisenoPdf.fuente(10, Font.BOLD, DisenoPdf.MORADO_MEDIO)));
        PdfPCell b = new PdfPCell(new Phrase(valor, DisenoPdf.fuente(10, Font.NORMAL, Color.BLACK)));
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
        String limpio = sinTildes.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return limpio.isEmpty() ? "mascota" : limpio;
    }
}
