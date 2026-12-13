package com.patitas.notificacion_service.webclient;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.patitas.notificacion_service.service.NegocioException;

/**
 * Consulta las cuentas en auth-service (GET /usuarios, solo ADMIN) para saber
 * a quién publicar un recordatorio dirigido a "todos", "clientes" o "personal".
 * Las tareas automáticas no tienen sesión: usan un token de sistema de 2 minutos.
 */
@Component
public class AuthClient {

    private final RestClient restClient;

    public AuthClient(@Value("${auth.service.url:http://localhost:8081/api/v1}") String authServiceUrl) {
        SimpleClientHttpRequestFactory tiempos = new SimpleClientHttpRequestFactory();
        tiempos.setConnectTimeout(3000);
        tiempos.setReadTimeout(5000);
        this.restClient = RestClient.builder()
            .baseUrl(authServiceUrl)
            .requestFactory(tiempos)
            .build();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RolResumen(String nombre) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UsuarioResumen(String correo, String nombre, Boolean activo, RolResumen rol) {

        public String nombreRol() {
            return rol == null || rol.nombre() == null ? "" : rol.nombre();
        }
    }

    public List<UsuarioResumen> listarUsuarios(String token) {
        try {
            UsuarioResumen[] usuarios = restClient.get()
                .uri("/usuarios")
                .header("Authorization", "Bearer " + token)
                .retrieve()
                .body(UsuarioResumen[].class);
            return usuarios == null ? List.of() : Arrays.asList(usuarios);
        } catch (RestClientException e) {
            throw new NegocioException("auth-service",
                "No se pudo consultar auth-service. Revisa que esté encendido.", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }
}
