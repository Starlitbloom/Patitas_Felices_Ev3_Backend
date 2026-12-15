package com.patitas.historial_service.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.patitas.historial_service.config.JwtUtil;
import com.patitas.historial_service.dto.AtencionRequest;
import com.patitas.historial_service.dto.VacunaRequest;
import com.patitas.historial_service.dto.VacunaResponse;
import com.patitas.historial_service.exception.RecursoNoEncontradoException;
import com.patitas.historial_service.model.RegistroClinico;
import com.patitas.historial_service.model.RegistroVacuna;
import com.patitas.historial_service.service.HistorialService;

/**
 * Pruebas del controller del historial clínico (atenciones y vacunas).
 * HistorialService se simula con Mockito.
 */
@WebMvcTest(controllers = HistorialController.class, excludeAutoConfiguration = {
    org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class
})
@AutoConfigureMockMvc(addFilters = false)
class HistorialControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private HistorialService servicio;
    @MockitoBean private JwtUtil jwtUtil;

    private static final String JSON_ATENCION = """
        { "fecha": "2026-11-20", "motivo": "Control anual", "diagnostico": "Sano",
          "tratamiento": "Sin tratamiento", "veterinario": "Dra. Fernanda Ríos", "servicios": ["Consulta general"] }""";

    private RegistroClinico atencion(Long id, Long mascotaId) {
        return new RegistroClinico(id, mascotaId, LocalDate.of(2026, 11, 20), "Control anual", "Sano",
            "Sin tratamiento", "Dra. Fernanda Ríos", new ArrayList<>(List.of("Consulta general")));
    }

    @Test
    void listarAtenciones_devuelve200() throws Exception {
        when(servicio.listarAtenciones(1L)).thenReturn(List.of(atencion(10L, 1L)));

        mockMvc.perform(get("/api/v1/historial/mascotas/1/atenciones"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(10))
            .andExpect(jsonPath("$[0].fecha").value("2026-11-20"))
            .andExpect(jsonPath("$[0].servicios[0]").value("Consulta general"));
    }

    @Test
    void crearAtencion_datosValidos_devuelve201() throws Exception {
        when(servicio.crearAtencion(eq(1L), any(AtencionRequest.class))).thenReturn(atencion(11L, 1L));

        mockMvc.perform(post("/api/v1/historial/mascotas/1/atenciones")
                .contentType(MediaType.APPLICATION_JSON).content(JSON_ATENCION))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(11))
            .andExpect(jsonPath("$.mascotaId").value(1));
    }

    @Test
    void crearAtencion_sinDiagnostico_devuelve400() throws Exception {
        mockMvc.perform(post("/api/v1/historial/mascotas/1/atenciones")
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON_ATENCION.replace("\"Sano\"", "\"\"")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campo").value("diagnostico"));

        verify(servicio, never()).crearAtencion(any(), any());
    }

    @Test
    void obtenerAtencion_noExiste_devuelve404() throws Exception {
        when(servicio.obtenerAtencion(99L)).thenThrow(new RecursoNoEncontradoException("Atencion no encontrada"));

        mockMvc.perform(get("/api/v1/historial/atenciones/99"))
            .andExpect(status().isNotFound());
    }

    @Test
    void actualizarAtencion_devuelve200() throws Exception {
        RegistroClinico editada = atencion(10L, 1L);
        editada.setDiagnostico("Otitis leve");
        when(servicio.actualizarAtencion(eq(10L), any(AtencionRequest.class))).thenReturn(editada);

        mockMvc.perform(put("/api/v1/historial/atenciones/10")
                .contentType(MediaType.APPLICATION_JSON).content(JSON_ATENCION))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.diagnostico").value("Otitis leve"));
    }

    @Test
    void eliminarAtencion_devuelve204() throws Exception {
        mockMvc.perform(delete("/api/v1/historial/atenciones/10"))
            .andExpect(status().isNoContent());

        verify(servicio).eliminarAtencion(10L);
    }

    @Test
    void crearVacuna_devuelveElEstadoCalculado() throws Exception {
        RegistroVacuna vacuna = new RegistroVacuna(5L, 1L, "Antirrábica",
            LocalDate.of(2026, 11, 1), LocalDate.of(2027, 11, 1));
        when(servicio.crearVacuna(eq(1L), any(VacunaRequest.class))).thenReturn(vacuna);
        when(servicio.aRespuesta(vacuna)).thenReturn(new VacunaResponse(5L, 1L, "Antirrábica",
            LocalDate.of(2026, 11, 1), LocalDate.of(2027, 11, 1), "al-dia"));

        mockMvc.perform(post("/api/v1/historial/mascotas/1/vacunas")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vacuna\":\"Antirrábica\",\"fecha\":\"2026-11-01\",\"proximoRefuerzo\":\"2027-11-01\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.vacuna").value("Antirrábica"))
            .andExpect(jsonPath("$.estado").value("al-dia"));
    }

    @Test
    void crearVacuna_sinRefuerzo_devuelve400() throws Exception {
        mockMvc.perform(post("/api/v1/historial/mascotas/1/vacunas")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vacuna\":\"Antirrábica\",\"fecha\":\"2026-11-01\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campo").value("proximoRefuerzo"));
    }

    @Test
    void eliminarVacuna_devuelve204() throws Exception {
        mockMvc.perform(delete("/api/v1/historial/vacunas/5"))
            .andExpect(status().isNoContent());

        verify(servicio).eliminarVacuna(5L);
    }
}
