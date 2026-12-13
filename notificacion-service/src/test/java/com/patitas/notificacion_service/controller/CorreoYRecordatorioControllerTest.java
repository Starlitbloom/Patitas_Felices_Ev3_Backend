package com.patitas.notificacion_service.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.patitas.notificacion_service.config.JwtUtil;
import com.patitas.notificacion_service.service.CorreoService;
import com.patitas.notificacion_service.service.NegocioException;
import com.patitas.notificacion_service.service.RecordatorioService;

/**
 * Pruebas de los endpoints de correo y recordatorios (capa web con servicios simulados).
 */
@WebMvcTest(controllers = { CorreoController.class, RecordatorioController.class }, excludeAutoConfiguration = {
    org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class
})
@AutoConfigureMockMvc(addFilters = false)
class CorreoYRecordatorioControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private CorreoService correoService;
    @MockitoBean private RecordatorioService recordatorioService;
    @MockitoBean private JwtUtil jwtUtil;

    @Test
    void enviarCorreo_returnOkConModo() throws Exception {
        when(correoService.enviar("camila.rojas@gmail.com", "Respuesta a tu consulta", "Hola", "Texto de prueba"))
            .thenReturn(false);
        when(correoService.estaHabilitado()).thenReturn(false);

        mockMvc.perform(post("/api/v1/notificaciones/correo")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "para": "camila.rojas@gmail.com", "asunto": "Respuesta a tu consulta",
                      "titulo": "Hola", "mensaje": "Texto de prueba" }"""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.enviado").value(false))
            .andExpect(jsonPath("$.modo").value("simulado"));
    }

    @Test
    void enviarCorreo_conDatosInvalidos_return400() throws Exception {
        when(correoService.enviar(eq("sin-arroba"), any(), any(), any()))
            .thenThrow(new NegocioException("para", "El correo del destinatario no es válido."));

        mockMvc.perform(post("/api/v1/notificaciones/correo")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "para": "sin-arroba", "asunto": "Hola", "mensaje": "Texto" }"""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campo").value("para"));
    }

    @Test
    void ejecutarRecordatorios_conFecha_usaEsaFecha() throws Exception {
        when(recordatorioService.enviarRecordatorios(LocalDate.of(2026, 12, 13)))
            .thenReturn(Map.of("fecha", "2026-12-13", "avisosCreados", 2));

        mockMvc.perform(post("/api/v1/notificaciones/recordatorios/ejecutar").param("fecha", "2026-12-13"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.avisosCreados").value(2));

        verify(recordatorioService).enviarRecordatorios(LocalDate.of(2026, 12, 13));
    }

    @Test
    void ejecutarRecordatorios_sinFecha_usaManana() throws Exception {
        LocalDate manana = LocalDate.now().plusDays(1);
        when(recordatorioService.enviarRecordatorios(manana)).thenReturn(Map.of("fecha", manana.toString()));

        mockMvc.perform(post("/api/v1/notificaciones/recordatorios/ejecutar"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.fecha").value(manana.toString()));
    }
}
