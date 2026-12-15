package com.patitas.auth_service.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.patitas.auth_service.config.JwtUtil;
import com.patitas.auth_service.model.Rol;
import com.patitas.auth_service.service.RolService;

@WebMvcTest(controllers = RolController.class, excludeAutoConfiguration = {
    org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class
})
@AutoConfigureMockMvc(addFilters = false)
class RolControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private RolService rolService;
    @MockitoBean private JwtUtil jwtUtil;

    @Test
    void listarRoles_devuelveLosTresRoles() throws Exception {
        when(rolService.listarRoles()).thenReturn(List.of(
            new Rol(Rol.ADMIN, "Administrador del sistema"),
            new Rol(Rol.RECEPCIONISTA, "Personal de la clínica"),
            new Rol(Rol.CLIENTE, "Dueño de mascota")));

        mockMvc.perform(get("/api/v1/roles"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(3))
            .andExpect(jsonPath("$[0].nombre").value("ADMIN"))
            .andExpect(jsonPath("$[2].nombre").value("CLIENTE"))
            // la lista de usuarios del rol nunca se expone (@JsonIgnore)
            .andExpect(jsonPath("$[0].usuarios").doesNotExist());
    }

    @Test
    void listarRoles_sinRoles_devuelveListaVacia() throws Exception {
        when(rolService.listarRoles()).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/roles"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
    }
}
