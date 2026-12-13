package com.patitas.notificacion_service.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.patitas.notificacion_service.config.JwtUtil;
import com.patitas.notificacion_service.model.DestinoRecordatorio;
import com.patitas.notificacion_service.model.RecordatorioProgramado;
import com.patitas.notificacion_service.service.NegocioException;
import com.patitas.notificacion_service.service.RecordatorioProgramadoService;

/**
 * Pruebas de los endpoints de recordatorios programados (servicio simulado).
 */
@WebMvcTest(controllers = RecordatorioProgramadoController.class, excludeAutoConfiguration = {
    org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class
})
@AutoConfigureMockMvc(addFilters = false)
class RecordatorioProgramadoControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private RecordatorioProgramadoService recordatorioService;
    @MockitoBean private JwtUtil jwtUtil;

    private final UsernamePasswordAuthenticationToken admin = new UsernamePasswordAuthenticationToken(
        "ma.calfileo@duoc.cl", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

    private RecordatorioProgramado ejemplo() {
        RecordatorioProgramado r = new RecordatorioProgramado();
        r.setId(1L);
        r.setTitulo("Campaña de vacunación");
        r.setMensaje("Este sábado vacunamos gratis.");
        r.setFechaHora(LocalDateTime.of(2026, 12, 20, 9, 0));
        r.setDestino(DestinoRecordatorio.CLIENTES);
        r.setEnviado(false);
        return r;
    }

    @Test
    void crear_return201() throws Exception {
        when(recordatorioService.crear(any(RecordatorioProgramado.class), eq("ma.calfileo@duoc.cl"))).thenReturn(ejemplo());

        mockMvc.perform(post("/api/v1/notificaciones/programados").principal(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "titulo": "Campaña de vacunación", "mensaje": "Este sábado vacunamos gratis.",
                      "fechaHora": "2026-12-20T09:00:00", "destino": "CLIENTES" }"""))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.destino").value("CLIENTES"))
            .andExpect(jsonPath("$.enviado").value(false));
    }

    @Test
    void crear_conDatosInvalidos_return400() throws Exception {
        when(recordatorioService.crear(any(RecordatorioProgramado.class), any()))
            .thenThrow(new NegocioException("fechaHora", "La fecha y hora deben ser futuras."));

        mockMvc.perform(post("/api/v1/notificaciones/programados").principal(admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "titulo": "Hola", "mensaje": "Texto", "fechaHora": "2020-01-01T09:00:00", "destino": "TODOS" }"""))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campo").value("fechaHora"));
    }

    @Test
    void listar_return200() throws Exception {
        when(recordatorioService.listar()).thenReturn(List.of(ejemplo()));

        mockMvc.perform(get("/api/v1/notificaciones/programados").principal(admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].titulo").value("Campaña de vacunación"));
    }

    @Test
    void eliminar_yaPublicado_return409() throws Exception {
        doThrow(new NegocioException("id", "Ya fue publicado", HttpStatus.CONFLICT)).when(recordatorioService).eliminar(1L);

        mockMvc.perform(delete("/api/v1/notificaciones/programados/1").principal(admin))
            .andExpect(status().isConflict());
    }
}
