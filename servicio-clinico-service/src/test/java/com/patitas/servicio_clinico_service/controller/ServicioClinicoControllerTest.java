package com.patitas.servicio_clinico_service.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.patitas.servicio_clinico_service.config.JwtUtil;
import com.patitas.servicio_clinico_service.dto.ServicioRequest;
import com.patitas.servicio_clinico_service.exception.ConflictoException;
import com.patitas.servicio_clinico_service.exception.RecursoNoEncontradoException;
import com.patitas.servicio_clinico_service.model.ServicioClinico;
import com.patitas.servicio_clinico_service.service.ServicioClinicoService;

/**
 * Pruebas del controller de servicios clínicos (CRUD por REST).
 * El service se simula con Mockito: aquí solo se prueba la ruta,
 * el código HTTP y el JSON que recibe el frontend.
 */
@WebMvcTest(controllers = ServicioClinicoController.class, excludeAutoConfiguration = {
    org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class
})
@AutoConfigureMockMvc(addFilters = false)
class ServicioClinicoControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ServicioClinicoService servicio;
    @MockitoBean private JwtUtil jwtUtil;

    private ServicioClinico nuevo(Long id, String grupo, String nombre, String... especies) {
        return new ServicioClinico(id, grupo, nombre, true, new ArrayList<>(List.of(especies)));
    }

    @Test
    void listar_conFiltros_devuelve200() throws Exception {
        when(servicio.listar("Gato", "Cirugía")).thenReturn(List.of(
            nuevo(1L, "Cirugía", "Esterilización hembra felina", "Gato")));

        mockMvc.perform(get("/api/v1/servicios").param("especie", "Gato").param("grupo", "Cirugía"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].nombre").value("Esterilización hembra felina"))
            .andExpect(jsonPath("$[0].especies[0]").value("Gato"));
    }

    @Test
    void listar_sinFiltros_devuelveTodos() throws Exception {
        when(servicio.listar(isNull(), isNull())).thenReturn(List.of(
            nuevo(1L, "Otros", "Consulta general"),
            nuevo(2L, "Exámenes", "Hemograma")));

        mockMvc.perform(get("/api/v1/servicios"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void obtener_noExiste_devuelve404() throws Exception {
        when(servicio.obtener(99L)).thenThrow(new RecursoNoEncontradoException("Servicio no encontrado"));

        mockMvc.perform(get("/api/v1/servicios/99"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.mensaje").value("Servicio no encontrado"));
    }

    @Test
    void crear_datosValidos_devuelve201() throws Exception {
        when(servicio.crear(any(ServicioRequest.class))).thenReturn(nuevo(5L, "Exámenes", "Perfil bioquímico"));

        mockMvc.perform(post("/api/v1/servicios").contentType(MediaType.APPLICATION_JSON)
                .content("{\"grupo\":\"Exámenes\",\"nombre\":\"Perfil bioquímico\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(5))
            .andExpect(jsonPath("$.activo").value(true));
    }

    @Test
    void crear_sinNombre_devuelve400ConElCampo() throws Exception {
        mockMvc.perform(post("/api/v1/servicios").contentType(MediaType.APPLICATION_JSON)
                .content("{\"grupo\":\"Exámenes\",\"nombre\":\"\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campo").value("nombre"));

        verify(servicio, never()).crear(any(ServicioRequest.class));
    }

    @Test
    void crear_nombreRepetido_devuelve409() throws Exception {
        when(servicio.crear(any(ServicioRequest.class))).thenThrow(new ConflictoException("Ya existe un servicio con ese nombre"));

        mockMvc.perform(post("/api/v1/servicios").contentType(MediaType.APPLICATION_JSON)
                .content("{\"grupo\":\"Otros\",\"nombre\":\"Consulta general\"}"))
            .andExpect(status().isConflict());
    }

    @Test
    void actualizar_devuelve200() throws Exception {
        when(servicio.actualizar(eq(1L), any(ServicioRequest.class))).thenReturn(nuevo(1L, "Otros", "Consulta de urgencia"));

        mockMvc.perform(put("/api/v1/servicios/1").contentType(MediaType.APPLICATION_JSON)
                .content("{\"grupo\":\"Otros\",\"nombre\":\"Consulta de urgencia\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nombre").value("Consulta de urgencia"));
    }

    @Test
    void eliminar_devuelve204() throws Exception {
        mockMvc.perform(delete("/api/v1/servicios/1"))
            .andExpect(status().isNoContent());

        verify(servicio).eliminar(1L);
    }

    @Test
    void eliminar_noExiste_devuelve404() throws Exception {
        doThrow(new RecursoNoEncontradoException("Servicio no encontrado")).when(servicio).eliminar(77L);

        mockMvc.perform(delete("/api/v1/servicios/77"))
            .andExpect(status().isNotFound());
    }
}
