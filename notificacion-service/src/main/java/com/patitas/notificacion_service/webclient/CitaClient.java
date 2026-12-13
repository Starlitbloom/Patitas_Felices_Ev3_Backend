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
 * Cliente para LEER las citas de cita-service (puerto 8086).
 * Lo usa el recordatorio diario; no crea ni modifica citas.
 */
@Component
public class CitaClient {

    private final RestClient restClient;

    public CitaClient(@Value("${cita.service.url:http://localhost:8086/api/v1}") String citaServiceUrl) {
        SimpleClientHttpRequestFactory tiempos = new SimpleClientHttpRequestFactory();
        tiempos.setConnectTimeout(3000);
        tiempos.setReadTimeout(5000);
        this.restClient = RestClient.builder()
            .baseUrl(citaServiceUrl)
            .requestFactory(tiempos)
            .build();
    }

    /** Datos de la cita que necesita el recordatorio (el resto se ignora). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CitaResumen(
        Long id,
        String correoUsuario,
        String correo,
        String dueno,
        String mascota,
        String servicio,
        String veterinarioNombre,
        String fecha,
        String hora,
        String estado) {}

    /** Todas las citas (GET /citas). Requiere un token de ADMIN. */
    public List<CitaResumen> listarCitas(String token) {
        try {
            CitaResumen[] citas = restClient.get()
                .uri("/citas")
                .header("Authorization", "Bearer " + token)
                .retrieve()
                .body(CitaResumen[].class);
            return citas == null ? List.of() : Arrays.asList(citas);
        } catch (RestClientException e) {
            throw new NegocioException("cita-service",
                "No se pudo consultar cita-service. Revisa que esté encendido.", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }
}
