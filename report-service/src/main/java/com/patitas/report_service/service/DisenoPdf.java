package com.patitas.report_service.service;

import java.awt.Color;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfGState;

/**
 * Colores, letras, logo y datos de la clínica que comparten los PDF
 * (carnet de la mascota y reporte general), para que se vean iguales que el sitio.
 */
final class DisenoPdf {

    static final Color MORADO = new Color(61, 42, 92);       // Títulos
    static final Color MORADO_MEDIO = new Color(108, 76, 160);
    static final Color ROSA = new Color(232, 111, 164);       // Acentos y la pata del QR
    static final Color ROSA_CLARO = new Color(253, 234, 242);
    static final Color LILA_CLARO = new Color(243, 238, 252);
    static final Color GRIS = new Color(110, 110, 120);
    static final Color BLANCO = Color.WHITE;
    static final Color TEXTO_OSCURO = new Color(45, 42, 69);   // Títulos del carnet
    static final Color SOMBRA = new Color(44, 31, 77);

    static final String CLINICA = "Veterinaria San Marcos";
    static final String MARCA = "Patitas Felices";
    static final String DIRECCION = "Rancagua, Región de O'Higgins";
    static final String TELEFONO = "+56 9 1234 5678";
    static final String CORREO = "contacto@patitasfelices.cl";
    static final String HORARIO = "Lunes a viernes · 09:00 - 19:00 hrs";

    /** Pesos de la letra Poppins incluida en src/main/resources/carnet/fuentes. */
    enum Peso { REGULAR, MEDIUM, BOLD }

    private static final Map<Peso, BaseFont> POPPINS = new HashMap<>();

    private DisenoPdf() {
    }

    static Font fuente(float tamano, int estilo, Color color) {
        return new Font(Font.HELVETICA, tamano, estilo, color);
    }

    /**
     * Letra Poppins (la misma del estilo del sitio). Si no se puede cargar, usa Helvetica.
     * IDENTITY_H permite tildes, ñ y símbolos como "·" o "°".
     */
    static synchronized BaseFont poppins(Peso peso) {
        return POPPINS.computeIfAbsent(peso, p -> {
            String archivo = switch (p) {
                case REGULAR -> "Poppins-Regular.ttf";
                case MEDIUM -> "Poppins-Medium.ttf";
                case BOLD -> "Poppins-Bold.ttf";
            };
            try (InputStream in = DisenoPdf.class.getResourceAsStream("/carnet/fuentes/" + archivo)) {
                if (in != null) {
                    return BaseFont.createFont(archivo, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, in.readAllBytes(), null);
                }
            } catch (Exception e) {
                // Se usa Helvetica más abajo
            }
            try {
                String helvetica = p == Peso.BOLD ? BaseFont.HELVETICA_BOLD : BaseFont.HELVETICA;
                return BaseFont.createFont(helvetica, BaseFont.WINANSI, BaseFont.NOT_EMBEDDED);
            } catch (Exception e) {
                throw new IllegalStateException("No se pudo cargar ninguna letra para el PDF", e);
            }
        });
    }

    static Font poppins(float tamano, Peso peso, Color color) {
        return new Font(poppins(peso), tamano, Font.NORMAL, color);
    }

    /** Achica la letra hasta que el texto quepa en el ancho indicado (mínimo 7 pt). */
    static Font ajustada(String texto, float tamano, Peso peso, Color color, float anchoMaximo) {
        BaseFont bf = poppins(peso);
        float t = tamano;
        while (t > 7 && bf.getWidthPoint(texto, t) > anchoMaximo) {
            t -= 0.5f;
        }
        return new Font(bf, t, Font.NORMAL, color);
    }

    /** Imagen de src/main/resources (ej: "/carnet/especies/gato.png"); null si no está. */
    static Image recurso(String ruta) {
        try (InputStream in = DisenoPdf.class.getResourceAsStream(ruta)) {
            return in == null ? null : Image.getInstance(in.readAllBytes());
        } catch (Exception e) {
            return null;
        }
    }

    /** Bytes de un archivo de src/main/resources; null si no está. */
    static byte[] bytesRecurso(String ruta) {
        try (InputStream in = DisenoPdf.class.getResourceAsStream(ruta)) {
            return in == null ? null : in.readAllBytes();
        } catch (Exception e) {
            return null;
        }
    }

    /** Agrega una imagen con transparencia (0 = invisible, 1 = normal). */
    static void imagenTransparente(PdfContentByte cb, Image imagen, float opacidad) throws Exception {
        cb.saveState();
        PdfGState estado = new PdfGState();
        estado.setFillOpacity(opacidad);
        cb.setGState(estado);
        cb.addImage(imagen);
        cb.restoreState();
    }

    /** Tarjeta blanca de esquinas redondeadas con una sombra suave debajo. */
    static void tarjetaConSombra(PdfContentByte cb, float x, float y, float ancho, float alto, float radio) {
        float[][] sombras = { { 6, 0.035f }, { 3, 0.05f } };
        for (float[] s : sombras) {
            cb.saveState();
            PdfGState estado = new PdfGState();
            estado.setFillOpacity(s[1]);
            cb.setGState(estado);
            cb.setColorFill(SOMBRA);
            cb.roundRectangle(x - s[0] / 2, y - s[0] - 1, ancho + s[0], alto + s[0], radio + s[0] / 2);
            cb.fill();
            cb.restoreState();
        }
        tarjeta(cb, x, y, ancho, alto, radio, BLANCO);
    }

    /** Logo de Patitas Felices (src/main/resources/carnet/logo-patitas.png); null si no está. */
    static Image logo() {
        try (InputStream in = DisenoPdf.class.getResourceAsStream("/carnet/logo-patitas.png")) {
            if (in == null) {
                return null;
            }
            return Image.getInstance(in.readAllBytes());
        } catch (Exception e) {
            return null;
        }
    }

    /** Rectángulo de color que cubre toda la página (se dibuja debajo del contenido). */
    static void fondo(PdfContentByte cb, float ancho, float alto, Color color) {
        cb.saveState();
        cb.setColorFill(color);
        cb.rectangle(0, 0, ancho, alto);
        cb.fill();
        cb.restoreState();
    }

    /** Rectángulo de esquinas redondeadas relleno. */
    static void tarjeta(PdfContentByte cb, float x, float y, float ancho, float alto, float radio, Color color) {
        cb.saveState();
        cb.setColorFill(color);
        cb.roundRectangle(x, y, ancho, alto, radio);
        cb.fill();
        cb.restoreState();
    }
}
