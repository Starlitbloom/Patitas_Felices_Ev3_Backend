package com.patitas.cita_service.webclient;

import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.patitas.cita_service.model.Cita;

/**
 * Comunicación con notificacion-service.
 *
 * Cuando el personal confirma una cita:
 * 1. Se crea un aviso en la campanita del cliente (POST /notificaciones).
 * 2. Se envía un correo al correo de contacto de la cita (POST /notificaciones/correo).
 *
 * Se reenvía el token de quien confirmó (ADMIN o RECEPCIONISTA).
 * Si notificacion-service no responde, la cita igual queda confirmada: solo se registra en el log.
 */
@Component
public class NotificacionClient {

    private static final Logger log = LoggerFactory.getLogger(NotificacionClient.class);

    private static final DateTimeFormatter FECHA =
            DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.forLanguageTag("es-CL"));

    private final RestClient restClient;

    public NotificacionClient(
            @Value("${notificacion.service.url:http://localhost:8089/api/v1}") String url) {

        SimpleClientHttpRequestFactory tiempos = new SimpleClientHttpRequestFactory();
        tiempos.setConnectTimeout(3000);
        tiempos.setReadTimeout(10000);

        this.restClient = RestClient.builder()
                .baseUrl(url)
                .requestFactory(tiempos)
                .build();
    }

    /** Texto del aviso, ej: "Tu cita de Vacunación para Michi quedó confirmada para el lunes 15 de diciembre a las 10:00 con Dr. Ignacio Pavez." */
    public static String mensajeConfirmacion(Cita cita) {
        String fecha = cita.getFecha() != null ? cita.getFecha().format(FECHA) : "";
        String hora = cita.getHora() != null ? cita.getHora().toString() : "";
        String veterinario = cita.getVeterinarioNombre() == null || cita.getVeterinarioNombre().isBlank()
                ? ""
                : " con " + cita.getVeterinarioNombre().trim();
        return "Tu cita de " + texto(cita.getServicio()) + " para " + texto(cita.getMascota())
                + " quedó confirmada para el " + fecha + " a las " + hora + veterinario + ".";
    }

    /**
     * Avisa al cliente que su cita fue confirmada (campanita + correo).
     *
     * @return cuántos avisos se lograron enviar (0, 1 o 2).
     */
    public int avisarCitaConfirmada(Cita cita, String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            return 0;
        }

        String mensaje = mensajeConfirmacion(cita);
        int enviados = 0;

        String cuenta = texto(cita.getCorreoUsuario());
        if (!cuenta.isEmpty()) {
            Map<String, Object> aviso = new LinkedHashMap<>();
            aviso.put("correoDestinatario", cuenta);
            aviso.put("titulo", "Cita confirmada");
            aviso.put("mensaje", mensaje.length() > 300 ? mensaje.substring(0, 297) + "..." : mensaje);
            aviso.put("tipo", "CITA");
            aviso.put("enlace", "/mis-citas");
            aviso.put("copiaPorCorreo", false); // El correo más completo se envía abajo
            if (enviar("/notificaciones", aviso, authHeader)) {
                enviados++;
            }
        }

        String contacto = !texto(cita.getCorreo()).isEmpty() ? texto(cita.getCorreo()) : cuenta;
        if (!contacto.isEmpty()) {
            Map<String, Object> correo = new LinkedHashMap<>();
            correo.put("para", contacto);
            correo.put("asunto", "Tu cita en Patitas Felices está confirmada");
            correo.put("titulo", "¡Cita confirmada!");
            correo.put("mensaje", "Hola " + texto(cita.getDueno()) + ",\n\n" + mensaje
                    + "\n\nTe esperamos en Veterinaria San Marcos. Si no puedes asistir, cancélala desde Mis citas.");
            if (enviar("/notificaciones/correo", correo, authHeader)) {
                enviados++;
            }
        }
        return enviados;
    }

    private boolean enviar(String ruta, Map<String, Object> cuerpo, String authHeader) {
        try {
            restClient.post()
                    .uri(ruta)
                    .header("Authorization", authHeader)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(cuerpo)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (RestClientException e) {
            log.warn("No se pudo avisar a notificacion-service ({}): {}", ruta, e.getMessage());
            return false;
        }
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.trim();
    }
}
