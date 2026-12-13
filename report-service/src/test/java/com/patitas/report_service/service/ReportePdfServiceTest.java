package com.patitas.report_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Pruebas del reporte general en PDF (ReporteService simulado).
 */
@ExtendWith(MockitoExtension.class)
class ReportePdfServiceTest {

    private static final String TOKEN = "Bearer token-admin";
    private static final String ADMIN = "ma.calfileo@duoc.cl";

    @Mock private ReporteService reporteService;

    @InjectMocks private ReportePdfService reportePdfService;

    private Map<String, Object> conteo(String nombre, long cantidad) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nombre", nombre);
        m.put("cantidad", cantidad);
        return m;
    }

    private Map<String, Object> reporteCompleto() {
        Map<String, Object> usuarios = new LinkedHashMap<>();
        usuarios.put("total", 12);
        usuarios.put("administradores", 1);
        usuarios.put("recepcionistas", 2);
        usuarios.put("clientes", 9);
        usuarios.put("porRegion", List.of(conteo("O'Higgins", 8), conteo("Metropolitana", 4)));

        Map<String, Object> mascotas = new LinkedHashMap<>();
        mascotas.put("total", 15);
        mascotas.put("porEstado", Map.of("alDia", 10, "tratamiento", 3, "pendiente", 2));
        mascotas.put("porEspecie", List.of(conteo("Perro", 9), conteo("Gato", 6)));

        Map<String, Object> citas = new LinkedHashMap<>();
        citas.put("total", 20);
        citas.put("pendientes", 5);
        citas.put("confirmadas", 12);
        citas.put("canceladas", 3);
        citas.put("porServicio", List.of(conteo("Consulta general", 11)));

        Map<String, Object> reporte = new LinkedHashMap<>();
        reporte.put("usuarios", usuarios);
        reporte.put("mascotas", mascotas);
        reporte.put("citas", citas);
        reporte.put("contacto", Map.of("total", 4, "pendiente", 1, "respondido", 3));
        reporte.put("notificaciones", Map.of("total", 30, "noLeidas", 7));
        Map<String, Object> satisfaccion = new LinkedHashMap<>();
        satisfaccion.put("total", 3);
        satisfaccion.put("promedioGeneral", 4.3);
        satisfaccion.put("porPregunta", List.of(
            Map.of("clave", "atencionVeterinario", "pregunta", "Atención del veterinario/a", "promedio", 4.7)));
        satisfaccion.put("porVeterinario", List.of(Map.of("nombre", "Dra. Paula Vidal", "cantidad", 2, "promedio", 4.5)));
        satisfaccion.put("porServicio", List.of());
        reporte.put("satisfaccion", satisfaccion);
        reporte.put("serviciosNoDisponibles", List.of());
        reporte.put("generadoPor", ADMIN);
        reporte.put("generadoEn", "2026-12-13T10:30:00");
        return reporte;
    }

    @Test
    void generar_devuelveUnPdfYUsaLosDatosDelReporte() {
        when(reporteService.reporteParaPdf(TOKEN, ADMIN)).thenReturn(reporteCompleto());

        ReportePdfService.ReportePdf reporte = reportePdfService.generar(TOKEN, ADMIN);

        assertEquals("%PDF", new String(reporte.pdf(), 0, 4, StandardCharsets.US_ASCII));
        assertTrue(reporte.pdf().length > 1000);
        assertTrue(reporte.nombreArchivo().startsWith("reporte-patitas-felices-"));
        assertTrue(reporte.nombreArchivo().endsWith(".pdf"));
        verify(reporteService).reporteParaPdf(TOKEN, ADMIN);
    }

    @Test
    void generar_conServiciosCaidos_igualGeneraElPdf() {
        Map<String, Object> reporte = new LinkedHashMap<>();
        reporte.put("usuarios", null);
        reporte.put("mascotas", null);
        reporte.put("citas", null);
        reporte.put("contacto", null);
        reporte.put("notificaciones", null);
        reporte.put("satisfaccion", null);
        reporte.put("serviciosNoDisponibles", List.of("auth-service", "cita-service"));
        when(reporteService.reporteParaPdf(TOKEN, ADMIN)).thenReturn(reporte);

        ReportePdfService.ReportePdf pdf = reportePdfService.generar(TOKEN, ADMIN);

        assertEquals("%PDF", new String(pdf.pdf(), 0, 4, StandardCharsets.US_ASCII));
    }

    @Test
    void etiqueta_separaPalabrasYPoneMayuscula() {
        assertEquals("No leidas", ReportePdfService.etiqueta("noLeidas"));
        assertEquals("Respondido", ReportePdfService.etiqueta("respondido"));
    }
}
