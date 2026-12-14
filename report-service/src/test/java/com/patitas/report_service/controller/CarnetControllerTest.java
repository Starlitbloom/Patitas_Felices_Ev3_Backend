package com.patitas.report_service.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.patitas.report_service.config.JwtUtil;
import com.patitas.report_service.service.CarnetService;
import com.patitas.report_service.service.NegocioException;

/**
 * Pruebas del endpoint del carnet (servicio simulado).
 */
@WebMvcTest(controllers = CarnetController.class, excludeAutoConfiguration = {
    org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class
})
@AutoConfigureMockMvc(addFilters = false)
class CarnetControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private CarnetService carnetService;
    @MockitoBean private JwtUtil jwtUtil;

    @Test
    void descargar_devuelvePdfComoAdjunto() throws Exception {
        byte[] pdf = "%PDF-1.4 prueba".getBytes();
        when(carnetService.generarCarnet(1L, "Bearer abc")).thenReturn(new CarnetService.Carnet("carnet-luna.pdf", pdf));

        mockMvc.perform(get("/api/v1/reportes/carnet/mascotas/1").header("Authorization", "Bearer abc"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_PDF))
            .andExpect(header().string("Content-Disposition", "attachment; filename=\"carnet-luna.pdf\""))
            .andExpect(content().bytes(pdf));
    }

    @Test
    void descargar_mascotaAjena_return404() throws Exception {
        when(carnetService.generarCarnet(99L, "Bearer abc")).thenThrow(new NegocioException("mascotaId",
            "No encontramos la mascota o no tienes permiso para verla.", HttpStatus.NOT_FOUND));

        mockMvc.perform(get("/api/v1/reportes/carnet/mascotas/99").header("Authorization", "Bearer abc"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.campo").value("mascotaId"));
    }

    @Test
    void qr_devuelveLaDireccionYLaImagen() throws Exception {
        when(carnetService.qrEncuesta(1L, "Bearer abc")).thenReturn(
            new CarnetService.QrEncuesta("http://192.168.1.50:5173/calificar?mascota=1", "data:image/png;base64,iVBOR"));

        mockMvc.perform(get("/api/v1/reportes/carnet/mascotas/1/qr").header("Authorization", "Bearer abc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.url").value("http://192.168.1.50:5173/calificar?mascota=1"))
            .andExpect(jsonPath("$.imagen").value("data:image/png;base64,iVBOR"));
    }
}
