package com.patitas.contacto_service.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.patitas.contacto_service.config.JwtUtil;
import com.patitas.contacto_service.model.EncuestaSatisfaccion;
import com.patitas.contacto_service.service.EncuestaService;
import com.patitas.contacto_service.service.NegocioException;

@WebMvcTest(controllers = EncuestaController.class, excludeAutoConfiguration = {
    org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class
})
@AutoConfigureMockMvc(addFilters = false)
class EncuestaControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private EncuestaService encuestaService;
    @MockitoBean private JwtUtil jwtUtil;

    private static final String JSON_ENCUESTA = """
        { "mascotaId": 2, "veterinario": "Dra. Paula Vidal", "servicio": "Consulta general",
          "atencionVeterinario": 5, "consulta": 5, "recepcion": 4, "instalaciones": 5, "recomendacion": 5 }""";

    @Test
    void responder_sinSesion_devuelve201() throws Exception {
        EncuestaSatisfaccion guardada = new EncuestaSatisfaccion();
        guardada.setId(1L);
        guardada.setAtencionVeterinario(5);
        guardada.setConsulta(5);
        guardada.setRecepcion(4);
        guardada.setInstalaciones(5);
        guardada.setRecomendacion(5);
        when(encuestaService.responder(any(EncuestaSatisfaccion.class), isNull())).thenReturn(guardada);

        mockMvc.perform(post("/api/v1/encuestas").contentType(MediaType.APPLICATION_JSON).content(JSON_ENCUESTA))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(1))
            .andExpect(jsonPath("$.promedio").value(4.8));
    }

    @Test
    void responder_conSesion_guardaElCorreo() throws Exception {
        when(encuestaService.responder(any(EncuestaSatisfaccion.class), eq("ma.calfileo@duoc.cl")))
            .thenReturn(new EncuestaSatisfaccion());

        mockMvc.perform(post("/api/v1/encuestas").contentType(MediaType.APPLICATION_JSON).content(JSON_ENCUESTA)
                .principal(new UsernamePasswordAuthenticationToken("ma.calfileo@duoc.cl", null,
                    List.of(new SimpleGrantedAuthority("ROLE_CLIENTE")))))
            .andExpect(status().isCreated());
    }

    @Test
    void responder_notaInvalida_devuelve400ConElCampo() throws Exception {
        when(encuestaService.responder(any(EncuestaSatisfaccion.class), isNull()))
            .thenThrow(new NegocioException("recepcion", "La nota debe estar entre 1 y 5 estrellas."));

        mockMvc.perform(post("/api/v1/encuestas").contentType(MediaType.APPLICATION_JSON).content(JSON_ENCUESTA))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campo").value("recepcion"));
    }

    @Test
    void estadisticas_devuelveElResumen() throws Exception {
        Map<String, Object> resumen = new LinkedHashMap<>();
        resumen.put("total", 3);
        resumen.put("promedioGeneral", 4.0);
        when(encuestaService.estadisticas()).thenReturn(resumen);

        mockMvc.perform(get("/api/v1/encuestas/estadisticas"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(3))
            .andExpect(jsonPath("$.promedioGeneral").value(4.0));
    }
}
