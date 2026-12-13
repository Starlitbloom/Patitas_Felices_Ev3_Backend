package com.patitas.auth_service.controller;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.patitas.auth_service.config.JwtUtil;
import com.patitas.auth_service.service.NegocioException;
import com.patitas.auth_service.service.RecuperacionService;
import com.patitas.auth_service.service.UsuarioService;

/**
 * Pruebas de los endpoints de recuperación de contraseña (servicio simulado).
 */
@WebMvcTest(controllers = RecuperacionController.class, excludeAutoConfiguration = {
    org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class
})
@AutoConfigureMockMvc(addFilters = false)
class RecuperacionControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private RecuperacionService recuperacionService;
    @MockitoBean private UsuarioService usuarioService;
    @MockitoBean private JwtUtil jwtUtil;

    @Test
    void recuperar_siempreRespondeLoMismo() throws Exception {
        mockMvc.perform(post("/api/v1/auth/recuperar")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"correo\": \"camila.rojas@gmail.com\" }"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mensaje").exists());

        verify(recuperacionService).solicitarCodigo("camila.rojas@gmail.com");
    }

    @Test
    void restablecer_correcto_returnOk() throws Exception {
        mockMvc.perform(post("/api/v1/auth/restablecer")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"correo\": \"camila.rojas@gmail.com\", \"codigo\": \"482913\", \"password\": \"nueva123\" }"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.mensaje").value("Tu contraseña fue cambiada. Ya puedes iniciar sesión."));

        verify(recuperacionService).restablecer("camila.rojas@gmail.com", "482913", "nueva123");
    }

    @Test
    void restablecer_codigoIncorrecto_return400ConCampo() throws Exception {
        doThrow(new NegocioException("codigo", "Código incorrecto. Te quedan 4 intentos."))
            .when(recuperacionService).restablecer("camila.rojas@gmail.com", "111111", "nueva123");

        mockMvc.perform(post("/api/v1/auth/restablecer")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"correo\": \"camila.rojas@gmail.com\", \"codigo\": \"111111\", \"password\": \"nueva123\" }"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.campo").value("codigo"))
            .andExpect(jsonPath("$.mensaje").value("Código incorrecto. Te quedan 4 intentos."));
    }
}
