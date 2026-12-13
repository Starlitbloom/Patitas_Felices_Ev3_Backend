package com.patitas.auth_service.webclient;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.patitas.auth_service.config.JwtUtil;

import lombok.extern.slf4j.Slf4j;

/**
 * Cliente para notificacion-service (puerto 8089): le pide enviar un correo.
 *
 * Como la recuperación de contraseña se hace SIN sesión, se usa un token de
 * sistema de 2 minutos (rol SISTEMA) firmado con la clave compartida.
 * Si notificacion-service está apagado, devuelve false y no se cae la petición.
 */
@Slf4j
@Component
public class NotificacionClient {

    private final RestClient restClient;
    private final JwtUtil jwtUtil;

    public NotificacionClient(@Value("${notificacion.service.url:http://localhost:8089/api/v1}") String url,
                              JwtUtil jwtUtil) {
        SimpleClientHttpRequestFactory tiempos = new SimpleClientHttpRequestFactory();
        tiempos.setConnectTimeout(3000);
        tiempos.setReadTimeout(10000);
        this.restClient = RestClient.builder().baseUrl(url).requestFactory(tiempos).build();
        this.jwtUtil = jwtUtil;
    }

    public boolean enviarCorreo(String para, String asunto, String titulo, String mensaje) {
        try {
            restClient.post()
                .uri("/notificaciones/correo")
                .header("Authorization", "Bearer " + jwtUtil.generarTokenSistema())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("para", para, "asunto", asunto, "titulo", titulo, "mensaje", mensaje))
                .retrieve()
                .toBodilessEntity();
            return true;
        } catch (RestClientException e) {
            log.warn("No se pudo pedir el correo a notificacion-service: {}", e.getMessage());
            return false;
        }
    }
}
