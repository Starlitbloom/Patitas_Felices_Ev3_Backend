package com.patitas.report_service.service;

import java.awt.Color;
import java.io.InputStream;

import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.pdf.PdfContentByte;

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

    static final String CLINICA = "Veterinaria San Marcos";
    static final String MARCA = "Patitas Felices";
    static final String DIRECCION = "Rancagua, Región de O'Higgins";
    static final String TELEFONO = "+56 9 1234 5678";
    static final String CORREO = "contacto@patitasfelices.cl";
    static final String HORARIO = "Lunes a viernes · 09:00 - 19:00 hrs";

    private DisenoPdf() {
    }

    static Font fuente(float tamano, int estilo, Color color) {
        return new Font(Font.HELVETICA, tamano, estilo, color);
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
