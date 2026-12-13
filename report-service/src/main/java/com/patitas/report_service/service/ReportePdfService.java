package com.patitas.report_service.service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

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

import lombok.RequiredArgsConstructor;

/**
 * Reporte general en PDF (botón "Exportar PDF" de la página Reportes, solo ADMIN).
 *
 * Usa los mismos datos que la página Reportes (ReporteService) y los ordena en un A4:
 * indicadores principales, usuarios, mascotas, citas, mensajes, satisfacción y notificaciones.
 * Cada tabla de conteo lleva una barra para que se lea como un gráfico.
 * Si un microservicio no respondió, su sección dice "sin datos" en vez de caerse.
 */
@Service
@RequiredArgsConstructor
public class ReportePdfService {

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");

    private final ReporteService reporteService;

    /** Nombre sugerido del archivo y los bytes del PDF. */
    public record ReportePdf(String nombreArchivo, byte[] pdf) {}

    public ReportePdf generar(String authHeader, String correoAdmin) {
        Map<String, Object> reporte = reporteService.reporteParaPdf(authHeader, correoAdmin);
        String nombre = "reporte-patitas-felices-" + LocalDate.now() + ".pdf";
        return new ReportePdf(nombre, crearPdf(reporte));
    }

    /* =========================================================
       PDF
    ========================================================= */

    private static final class Encabezado extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            float ancho = document.getPageSize().getWidth();
            cb.saveState();
            cb.setColorFill(DisenoPdf.ROSA);
            cb.rectangle(0, document.getPageSize().getHeight() - 6, ancho, 6);
            cb.fill();
            cb.restoreState();
            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER,
                new Phrase(DisenoPdf.MARCA + " · " + DisenoPdf.CLINICA + " · página " + writer.getPageNumber(),
                    DisenoPdf.fuente(8, Font.NORMAL, DisenoPdf.GRIS)),
                ancho / 2, 20, 0);
        }
    }

    byte[] crearPdf(Map<String, Object> reporte) {
        try {
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            Document doc = new Document(PageSize.A4, 40, 40, 36, 40);
            PdfWriter writer = PdfWriter.getInstance(doc, salida);
            writer.setPageEvent(new Encabezado());
            doc.open();

            cabecera(doc, reporte);
            indicadores(doc, reporte);

            Map<String, Object> usuarios = mapa(reporte.get("usuarios"));
            doc.add(titulo("Usuarios"));
            if (usuarios == null) {
                doc.add(sinDatos("auth-service"));
            } else {
                doc.add(tablaClaveValor(
                    "Administradores", usuarios.get("administradores"),
                    "Recepcionistas", usuarios.get("recepcionistas"),
                    "Clientes", usuarios.get("clientes"),
                    "Nuevos esta semana", usuarios.get("nuevosEstaSemana"),
                    "Con foto de perfil", usuarios.get("conFotoPerfil")));
                doc.add(subtitulo("Usuarios por región"));
                doc.add(tablaConteo(lista(usuarios.get("porRegion")), "nombre", "Región"));
                List<Map<String, Object>> comunas = lista(usuarios.get("topComunas"));
                if (!comunas.isEmpty()) {
                    doc.add(subtitulo("Comunas con más usuarios"));
                    doc.add(tablaConteo(comunas, "comuna", "Comuna"));
                }
            }

            Map<String, Object> mascotas = mapa(reporte.get("mascotas"));
            doc.add(titulo("Mascotas"));
            if (mascotas == null) {
                doc.add(sinDatos("mascota-service"));
            } else {
                Map<String, Object> porEstado = mapa(mascotas.get("porEstado"));
                doc.add(tablaClaveValor(
                    "Al día", porEstado == null ? null : porEstado.get("alDia"),
                    "En tratamiento", porEstado == null ? null : porEstado.get("tratamiento"),
                    "Controles pendientes", porEstado == null ? null : porEstado.get("pendiente"),
                    "Con datos incompletos", mascotas.get("conDatosIncompletos"),
                    "Solicitudes de cambio pendientes", mascotas.get("solicitudesPendientes")));
                doc.add(subtitulo("Mascotas por especie"));
                doc.add(tablaConteo(lista(mascotas.get("porEspecie")), "nombre", "Especie"));
            }

            Map<String, Object> citas = mapa(reporte.get("citas"));
            doc.add(titulo("Citas"));
            if (citas == null) {
                doc.add(sinDatos("cita-service"));
            } else {
                doc.add(tablaClaveValor(
                    "Pendientes", citas.get("pendientes"),
                    "Confirmadas", citas.get("confirmadas"),
                    "Canceladas", citas.get("canceladas")));
                doc.add(subtitulo("Servicios más solicitados"));
                doc.add(tablaConteo(lista(citas.get("porServicio")), "nombre", "Servicio"));
            }

            doc.add(titulo("Mensajes de contacto"));
            Map<String, Object> contacto = mapa(reporte.get("contacto"));
            doc.add(contacto == null ? sinDatos("contacto-service") : tablaDeMapa(contacto));

            doc.add(titulo("Satisfacción de clientes"));
            Map<String, Object> satisfaccion = mapa(reporte.get("satisfaccion"));
            if (satisfaccion == null) {
                doc.add(sinDatos("contacto-service"));
            } else if (largo(satisfaccion.get("total")) == 0) {
                doc.add(new Paragraph("Todavía no hay encuestas respondidas.", DisenoPdf.fuente(9, Font.ITALIC, DisenoPdf.GRIS)));
            } else {
                doc.add(tablaClaveValor(
                    "Promedio general (de 5 estrellas)", satisfaccion.get("promedioGeneral"),
                    "Encuestas respondidas", satisfaccion.get("total")));
                doc.add(subtitulo("Promedio por pregunta"));
                doc.add(tablaPromedios(lista(satisfaccion.get("porPregunta")), "pregunta", "Pregunta", false));
                List<Map<String, Object>> porVeterinario = lista(satisfaccion.get("porVeterinario"));
                if (!porVeterinario.isEmpty()) {
                    doc.add(subtitulo("Promedio por veterinario"));
                    doc.add(tablaPromedios(porVeterinario, "nombre", "Veterinario", true));
                }
                List<Map<String, Object>> porServicio = lista(satisfaccion.get("porServicio"));
                if (!porServicio.isEmpty()) {
                    doc.add(subtitulo("Promedio por servicio"));
                    doc.add(tablaPromedios(porServicio, "nombre", "Servicio", true));
                }
            }

            doc.add(titulo("Notificaciones"));
            Map<String, Object> notificaciones = mapa(reporte.get("notificaciones"));
            doc.add(notificaciones == null ? sinDatos("notificacion-service") : tablaDeMapa(notificaciones));

            Object servicios = reporte.get("serviciosNoDisponibles");
            if (servicios instanceof List<?> l && !l.isEmpty()) {
                Paragraph aviso = new Paragraph("Servicios que no respondieron al generar el reporte: "
                    + String.join(", ", l.stream().map(o -> String.valueOf(o)).toList()) + ".",
                    DisenoPdf.fuente(9, Font.ITALIC, DisenoPdf.ROSA));
                aviso.setSpacingBefore(14);
                doc.add(aviso);
            }

            doc.close();
            return salida.toByteArray();
        } catch (Exception e) {
            throw new NegocioException("reporte", "No se pudo generar el reporte en PDF.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /* ---------- Partes del documento ---------- */

    private void cabecera(Document doc, Map<String, Object> reporte) throws Exception {
        PdfPTable t = new PdfPTable(new float[] { 1.3f, 2.7f });
        t.setWidthPercentage(100);

        Image logo = DisenoPdf.logo();
        PdfPCell celdaLogo = logo == null ? new PdfPCell(new Phrase(DisenoPdf.MARCA)) : new PdfPCell(logo, true);
        celdaLogo.setBorder(Rectangle.NO_BORDER);
        celdaLogo.setVerticalAlignment(Element.ALIGN_MIDDLE);
        celdaLogo.setPaddingRight(10);
        t.addCell(celdaLogo);

        Paragraph textos = new Paragraph();
        textos.add(new Phrase("Reporte general\n", DisenoPdf.fuente(20, Font.BOLD, DisenoPdf.MORADO)));
        textos.add(new Phrase(DisenoPdf.CLINICA + " · Rancagua\n", DisenoPdf.fuente(10, Font.NORMAL, DisenoPdf.GRIS)));
        textos.add(new Phrase("Generado el " + fechaGeneracion(reporte.get("generadoEn"))
            + " por " + texto(reporte.get("generadoPor"), "—"), DisenoPdf.fuente(9, Font.NORMAL, DisenoPdf.GRIS)));
        PdfPCell celdaTexto = new PdfPCell();
        celdaTexto.addElement(textos);
        celdaTexto.setBorder(Rectangle.NO_BORDER);
        celdaTexto.setVerticalAlignment(Element.ALIGN_MIDDLE);
        t.addCell(celdaTexto);

        t.setSpacingAfter(12);
        doc.add(t);
    }

    /** Fila de 4 tarjetas: usuarios, mascotas, citas y mensajes. */
    private void indicadores(Document doc, Map<String, Object> reporte) throws Exception {
        PdfPTable t = new PdfPTable(4);
        t.setWidthPercentage(100);
        t.setSpacingAfter(6);
        tarjeta(t, "Usuarios", total(reporte.get("usuarios")));
        tarjeta(t, "Mascotas", total(reporte.get("mascotas")));
        tarjeta(t, "Citas", total(reporte.get("citas")));
        tarjeta(t, "Mensajes", total(reporte.get("contacto")));
        doc.add(t);
    }

    private static void tarjeta(PdfPTable t, String etiqueta, String valor) {
        Paragraph p = new Paragraph();
        p.setAlignment(Element.ALIGN_CENTER);
        p.add(new Phrase(valor + "\n", DisenoPdf.fuente(22, Font.BOLD, DisenoPdf.MORADO)));
        p.add(new Phrase(etiqueta, DisenoPdf.fuente(9, Font.NORMAL, DisenoPdf.GRIS)));
        PdfPCell c = new PdfPCell();
        c.addElement(p);
        c.setBackgroundColor(DisenoPdf.LILA_CLARO);
        c.setBorderColor(DisenoPdf.BLANCO);
        c.setBorderWidth(4);
        c.setPaddingBottom(10);
        t.addCell(c);
    }

    private static Paragraph titulo(String texto) {
        Paragraph p = new Paragraph(texto, DisenoPdf.fuente(14, Font.BOLD, DisenoPdf.MORADO));
        p.setSpacingBefore(14);
        p.setSpacingAfter(6);
        return p;
    }

    private static Paragraph subtitulo(String texto) {
        Paragraph p = new Paragraph(texto, DisenoPdf.fuente(10, Font.BOLD, DisenoPdf.MORADO_MEDIO));
        p.setSpacingBefore(8);
        p.setSpacingAfter(4);
        return p;
    }

    private static Paragraph sinDatos(String servicio) {
        return new Paragraph("Sin datos: " + servicio + " no respondió.", DisenoPdf.fuente(9, Font.ITALIC, DisenoPdf.GRIS));
    }

    /** Pares etiqueta/valor en 2 columnas. */
    private static PdfPTable tablaClaveValor(Object... pares) {
        PdfPTable t = new PdfPTable(new float[] { 3f, 1f, 3f, 1f });
        t.setWidthPercentage(100);
        for (int i = 0; i < pares.length; i += 2) {
            t.addCell(celdaTexto(String.valueOf(pares[i]), DisenoPdf.fuente(9, Font.NORMAL, Color.DARK_GRAY)));
            t.addCell(celdaTexto(numero(pares[i + 1]), DisenoPdf.fuente(10, Font.BOLD, DisenoPdf.MORADO)));
        }
        if ((pares.length / 2) % 2 == 1) {
            t.addCell(celdaTexto("", DisenoPdf.fuente(9, Font.NORMAL, Color.BLACK)));
            t.addCell(celdaTexto("", DisenoPdf.fuente(9, Font.NORMAL, Color.BLACK)));
        }
        return t;
    }

    /** Tabla de un mapa { clave: número } (estadísticas de contacto y notificaciones). */
    private static PdfPTable tablaDeMapa(Map<String, Object> datos) {
        Object[] pares = datos.entrySet().stream()
            .flatMap(e -> java.util.stream.Stream.of(etiqueta(e.getKey()), e.getValue()))
            .toArray();
        return tablaClaveValor(pares);
    }

    /** Tabla nombre / cantidad / barra proporcional al máximo. */
    PdfPTable tablaConteo(List<Map<String, Object>> filas, String clave, String encabezado) {
        PdfPTable t = new PdfPTable(new float[] { 2.2f, 0.8f, 3f });
        t.setWidthPercentage(100);
        t.setHeaderRows(1);
        for (String h : new String[] { encabezado, "Cantidad", "" }) {
            PdfPCell c = new PdfPCell(new Phrase(h, DisenoPdf.fuente(9, Font.BOLD, DisenoPdf.BLANCO)));
            c.setBackgroundColor(DisenoPdf.MORADO_MEDIO);
            c.setBorderColor(DisenoPdf.MORADO_MEDIO);
            c.setPadding(4);
            t.addCell(c);
        }
        if (filas.isEmpty()) {
            PdfPCell c = celdaTexto("Sin registros.", DisenoPdf.fuente(9, Font.ITALIC, DisenoPdf.GRIS));
            c.setColspan(3);
            t.addCell(c);
            return t;
        }
        long maximo = filas.stream().mapToLong(f -> largo(f.get("cantidad"))).max().orElse(1);
        for (Map<String, Object> f : filas) {
            long cantidad = largo(f.get("cantidad"));
            t.addCell(celdaTexto(texto(f.get(clave), "—"), DisenoPdf.fuente(9, Font.NORMAL, Color.BLACK)));
            t.addCell(celdaTexto(String.valueOf(cantidad), DisenoPdf.fuente(9, Font.BOLD, DisenoPdf.MORADO)));
            t.addCell(barra(maximo == 0 ? 0 : (float) cantidad / maximo));
        }
        return t;
    }

    /** Tabla nombre / promedio (★ de 5) / barra; con "cantidad" de encuestas si se pide. */
    PdfPTable tablaPromedios(List<Map<String, Object>> filas, String clave, String encabezado, boolean conCantidad) {
        String[] titulos = conCantidad
            ? new String[] { encabezado, "Encuestas", "Promedio", "" }
            : new String[] { encabezado, "Promedio", "" };
        PdfPTable t = new PdfPTable(conCantidad ? new float[] { 2.2f, 0.8f, 0.8f, 2.4f } : new float[] { 2.6f, 0.8f, 2.8f });
        t.setWidthPercentage(100);
        t.setHeaderRows(1);
        for (String h : titulos) {
            PdfPCell c = new PdfPCell(new Phrase(h, DisenoPdf.fuente(9, Font.BOLD, DisenoPdf.BLANCO)));
            c.setBackgroundColor(DisenoPdf.MORADO_MEDIO);
            c.setBorderColor(DisenoPdf.MORADO_MEDIO);
            c.setPadding(4);
            t.addCell(c);
        }
        for (Map<String, Object> f : filas) {
            double promedio = decimal(f.get("promedio"));
            t.addCell(celdaTexto(texto(f.get(clave), "—"), DisenoPdf.fuente(9, Font.NORMAL, Color.BLACK)));
            if (conCantidad) {
                t.addCell(celdaTexto(numero(f.get("cantidad")), DisenoPdf.fuente(9, Font.NORMAL, Color.BLACK)));
            }
            t.addCell(celdaTexto(String.format(java.util.Locale.US, "%.1f", promedio),
                DisenoPdf.fuente(9, Font.BOLD, DisenoPdf.MORADO)));
            t.addCell(barra((float) (promedio / 5)));
        }
        return t;
    }

    /** Celda con una barra rosada del porcentaje indicado (0 a 1). */
    private static PdfPCell barra(float proporcion) {
        float lleno = Math.max(0.02f, Math.min(1f, proporcion));
        PdfPTable barra = new PdfPTable(new float[] { lleno, Math.max(0.0001f, 1f - lleno) });
        barra.setWidthPercentage(100);
        PdfPCell a = new PdfPCell(new Phrase(" ", DisenoPdf.fuente(6, Font.NORMAL, Color.BLACK)));
        a.setBackgroundColor(DisenoPdf.ROSA);
        a.setBorder(Rectangle.NO_BORDER);
        a.setFixedHeight(9);
        PdfPCell b = new PdfPCell(new Phrase(" ", DisenoPdf.fuente(6, Font.NORMAL, Color.BLACK)));
        b.setBackgroundColor(DisenoPdf.ROSA_CLARO);
        b.setBorder(Rectangle.NO_BORDER);
        b.setFixedHeight(9);
        barra.addCell(a);
        barra.addCell(b);
        PdfPCell c = new PdfPCell(barra);
        c.setPadding(5);
        c.setBorderColor(DisenoPdf.LILA_CLARO);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return c;
    }

    private static PdfPCell celdaTexto(String texto, Font f) {
        PdfPCell c = new PdfPCell(new Phrase(texto, f));
        c.setPadding(4);
        c.setBorderColor(DisenoPdf.LILA_CLARO);
        return c;
    }

    /* ---------- Ayudas ---------- */

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapa(Object valor) {
        return valor instanceof Map<?, ?> m ? (Map<String, Object>) m : null;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> lista(Object valor) {
        return valor instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
    }

    private static String total(Object seccion) {
        Map<String, Object> m = mapa(seccion);
        return m == null ? "—" : numero(m.get("total"));
    }

    private static String numero(Object valor) {
        return valor == null ? "—" : valor.toString();
    }

    private static long largo(Object valor) {
        try {
            return Long.parseLong(String.valueOf(valor));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static double decimal(Object valor) {
        try {
            return Double.parseDouble(String.valueOf(valor));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String texto(Object valor, String siVacio) {
        return valor == null || valor.toString().isBlank() ? siVacio : valor.toString();
    }

    /** "noLeidas" -> "No leidas", "respondido" -> "Respondido". */
    static String etiqueta(String clave) {
        String conEspacios = clave.replaceAll("([a-z])([A-Z])", "$1 $2").replace('_', ' ').toLowerCase();
        return conEspacios.isEmpty() ? conEspacios : Character.toUpperCase(conEspacios.charAt(0)) + conEspacios.substring(1);
    }

    private static String fechaGeneracion(Object valor) {
        try {
            return LocalDateTime.parse(String.valueOf(valor)).format(FECHA_HORA);
        } catch (Exception e) {
            return LocalDateTime.now().format(FECHA_HORA);
        }
    }
}
