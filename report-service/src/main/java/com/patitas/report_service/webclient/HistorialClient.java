package com.patitas.report_service.webclient;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Cliente de historial-service (puerto 8083): solo lectura de las vacunas y atenciones para el carnet. */
@Component
public class HistorialClient extends ClienteBase {

    public HistorialClient(@Value("${historial.service.url:http://localhost:8083/api/v1}") String url,
                           @Value("${webclient.timeout-segundos}") long timeoutSegundos) {
        super(url, timeoutSegundos);
    }

    @Override
    public String nombreServicio() {
        return "historial-service";
    }

    /** GET /historial/mascotas/{id}/vacunas: vacuna, fecha, proximoRefuerzo y estado (al-dia, proxima, atrasada). */
    public Optional<List<Map<String, Object>>> listarVacunas(Long mascotaId, String authHeader) {
        return getLista("/historial/mascotas/" + mascotaId + "/vacunas", authHeader);
    }

    /** GET /historial/mascotas/{id}/atenciones: fecha, motivo, diagnóstico, tratamiento y veterinario. */
    public Optional<List<Map<String, Object>>> listarAtenciones(Long mascotaId, String authHeader) {
        return getLista("/historial/mascotas/" + mascotaId + "/atenciones", authHeader);
    }
}
