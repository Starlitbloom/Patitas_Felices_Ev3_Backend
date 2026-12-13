package com.patitas.notificacion_service.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.patitas.notificacion_service.config.JwtUtil;
import com.patitas.notificacion_service.model.Notificacion;
import com.patitas.notificacion_service.model.TipoNotificacion;
import com.patitas.notificacion_service.repository.NotificacionRepository;
import com.patitas.notificacion_service.webclient.CitaClient;
import com.patitas.notificacion_service.webclient.CitaClient.CitaResumen;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Recordatorios automáticos de citas.
 *
 * Todos los días (recordatorios.cron, por defecto 09:00) revisa las citas del día
 * siguiente en cita-service y, por cada cita Pendiente o Confirmada:
 *   1. Crea un aviso en la campanita del cliente.
 *   2. Le envía un correo con el detalle.
 * Cada recordatorio se guarda con una "referencia" única, así nunca se envía dos veces.
 *
 * Comunicación entre microservicios: notificacion-service → cita-service (solo lectura),
 * con un token de sistema de 2 minutos porque no hay un usuario con sesión detrás.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecordatorioService {

    static final String CORREO_SISTEMA = "sistema@patitasfelices.cl";
    private static final DateTimeFormatter FORMATO_FECHA =
        DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.forLanguageTag("es-CL"));

    private final CitaClient citaClient;
    private final JwtUtil jwtUtil;
    private final NotificacionRepository notificacionRepository;
    private final CorreoService correoService;

    /** Tarea programada: avisa a quienes tienen cita mañana. */
    @Scheduled(cron = "${recordatorios.cron:0 0 9 * * *}", zone = "America/Santiago")
    public void recordatoriosProgramados() {
        try {
            Map<String, Object> resultado = enviarRecordatorios(LocalDate.now().plusDays(1));
            log.info("Recordatorios de citas: {}", resultado);
        } catch (NegocioException e) {
            log.warn("No se enviaron los recordatorios: {}", e.getMessage());
        }
    }

    /**
     * Envía los recordatorios de las citas de una fecha.
     * También se puede ejecutar a mano desde el panel (RecordatorioController).
     */
    @Transactional
    public Map<String, Object> enviarRecordatorios(LocalDate fecha) {
        String token = jwtUtil.generarTokenSistema("ADMIN", CORREO_SISTEMA);
        List<CitaResumen> citas = citaClient.listarCitas(token);

        int delDia = 0;
        int avisos = 0;
        int correos = 0;
        int yaAvisadas = 0;

        for (CitaResumen cita : citas) {
            if (!fecha.toString().equals(cita.fecha()) || !estaActiva(cita.estado())) {
                continue;
            }
            delDia++;

            String referencia = "recordatorio-cita-" + cita.id() + "-" + cita.fecha();
            if (notificacionRepository.existsByReferencia(referencia)) {
                yaAvisadas++;
                continue;
            }

            String destinatario = !texto(cita.correoUsuario()).isEmpty() ? cita.correoUsuario() : cita.correo();
            if (texto(destinatario).isEmpty()) {
                continue;
            }

            String mensaje = mensaje(cita, fecha);

            Notificacion aviso = new Notificacion();
            aviso.setCorreoDestinatario(destinatario.trim().toLowerCase());
            aviso.setTitulo("Recordatorio de cita");
            aviso.setMensaje(mensaje.length() > 300 ? mensaje.substring(0, 297) + "..." : mensaje);
            aviso.setTipo(TipoNotificacion.CITA);
            aviso.setEnlace("/mis-citas");
            aviso.setLeida(false);
            aviso.setCreadaPor(CORREO_SISTEMA);
            aviso.setReferencia(referencia);
            notificacionRepository.save(aviso);
            avisos++;

            // El correo va al correo de contacto que el cliente dejó en la cita
            String correoContacto = !texto(cita.correo()).isEmpty() ? cita.correo() : destinatario;
            try {
                if (correoService.enviar(correoContacto, "Recordatorio de tu cita en Patitas Felices",
                        "¡Te esperamos mañana!", mensaje)) {
                    correos++;
                }
            } catch (NegocioException e) {
                log.warn("Recordatorio sin correo para la cita {}: {}", cita.id(), e.getMessage());
            }
        }

        Map<String, Object> resultado = new LinkedHashMap<>();
        resultado.put("fecha", fecha.toString());
        resultado.put("citasDelDia", delDia);
        resultado.put("avisosCreados", avisos);
        resultado.put("correosEnviados", correos);
        resultado.put("yaAvisadas", yaAvisadas);
        resultado.put("modoCorreo", correoService.estaHabilitado() ? "smtp" : "simulado");
        return resultado;
    }

    private static boolean estaActiva(String estado) {
        return "pendiente".equalsIgnoreCase(texto(estado)) || "confirmada".equalsIgnoreCase(texto(estado));
    }

    private static String mensaje(CitaResumen cita, LocalDate fecha) {
        String veterinario = texto(cita.veterinarioNombre()).isEmpty() ? "" : " con " + cita.veterinarioNombre().trim();
        return "Mañana, " + fecha.format(FORMATO_FECHA) + ", a las " + texto(cita.hora())
            + " tienes la cita de " + texto(cita.mascota()) + " (" + texto(cita.servicio()) + ")" + veterinario
            + ". Si no puedes asistir, cancélala desde Mis citas.";
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.trim();
    }
}
