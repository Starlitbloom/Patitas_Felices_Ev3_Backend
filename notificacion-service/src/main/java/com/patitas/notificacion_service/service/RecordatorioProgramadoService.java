package com.patitas.notificacion_service.service;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.patitas.notificacion_service.config.JwtUtil;
import com.patitas.notificacion_service.model.DestinoRecordatorio;
import com.patitas.notificacion_service.model.Notificacion;
import com.patitas.notificacion_service.model.RecordatorioProgramado;
import com.patitas.notificacion_service.model.TipoNotificacion;
import com.patitas.notificacion_service.repository.NotificacionRepository;
import com.patitas.notificacion_service.repository.RecordatorioProgramadoRepository;
import com.patitas.notificacion_service.webclient.AuthClient;
import com.patitas.notificacion_service.webclient.AuthClient.UsuarioResumen;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Recordatorios que el personal programa desde el panel.
 *
 * - Se crean con fecha, hora, destinatarios y texto.
 * - Cada minuto, publicarPendientes() revisa cuáles ya llegaron a su hora y crea
 *   un aviso en la campanita de cada destinatario (y un correo si se pidió).
 * - Mientras no se publique, se puede eliminar. Ya publicado queda como historial.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecordatorioProgramadoService {

    static final String CORREO_SISTEMA = "sistema@patitasfelices.cl";
    private static final String PATRON_CORREO = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$";

    private final RecordatorioProgramadoRepository recordatorioRepository;
    private final NotificacionRepository notificacionRepository;
    private final AuthClient authClient;
    private final JwtUtil jwtUtil;
    private final CorreoService correoService;

    /* ---------------- CREAR ---------------- */

    @Transactional
    public RecordatorioProgramado crear(RecordatorioProgramado datos, String creador) {
        String titulo = texto(datos.getTitulo());
        if (titulo.length() < 3 || titulo.length() > 80) {
            throw new NegocioException("titulo", "El título debe tener entre 3 y 80 caracteres.");
        }
        String mensaje = texto(datos.getMensaje());
        if (mensaje.length() < 3 || mensaje.length() > 300) {
            throw new NegocioException("mensaje", "El mensaje debe tener entre 3 y 300 caracteres.");
        }
        if (datos.getFechaHora() == null) {
            throw new NegocioException("fechaHora", "Indica la fecha y hora del recordatorio.");
        }
        // Un minuto de margen, para no rechazar "ahora mismo"
        if (datos.getFechaHora().isBefore(LocalDateTime.now().minusMinutes(1))) {
            throw new NegocioException("fechaHora", "La fecha y hora deben ser futuras.");
        }
        if (datos.getDestino() == null) {
            throw new NegocioException("destino", "Indica a quién va dirigido el recordatorio.");
        }
        String correo = texto(datos.getCorreoDestinatario()).toLowerCase();
        if (datos.getDestino() == DestinoRecordatorio.USUARIO
                && (!correo.matches(PATRON_CORREO) || correo.length() > 100)) {
            throw new NegocioException("correoDestinatario", "Indica un correo válido para el destinatario.");
        }
        String enlace = texto(datos.getEnlace());
        if (!enlace.isEmpty() && (!enlace.startsWith("/") || enlace.length() > 150)) {
            throw new NegocioException("enlace", "El enlace debe ser una ruta del sitio que empiece con '/'.");
        }

        RecordatorioProgramado nuevo = new RecordatorioProgramado();
        nuevo.setTitulo(titulo);
        nuevo.setMensaje(mensaje);
        nuevo.setEnlace(enlace.isEmpty() ? null : enlace);
        nuevo.setFechaHora(datos.getFechaHora().withSecond(0).withNano(0));
        nuevo.setDestino(datos.getDestino());
        nuevo.setCorreoDestinatario(datos.getDestino() == DestinoRecordatorio.USUARIO ? correo : null);
        nuevo.setEnviarCorreo(Boolean.TRUE.equals(datos.getEnviarCorreo()));
        nuevo.setEnviado(false);
        nuevo.setCreadoPor(creador);
        return recordatorioRepository.save(nuevo);
    }

    /* ---------------- LEER / ELIMINAR ---------------- */

    @Transactional(readOnly = true)
    public List<RecordatorioProgramado> listar() {
        return recordatorioRepository.findAllByOrderByFechaHoraDesc();
    }

    @Transactional
    public void eliminar(Long id) {
        RecordatorioProgramado r = recordatorioRepository.findById(id)
            .orElseThrow(() -> new NegocioException("id", "El recordatorio con id " + id + " no existe.", HttpStatus.NOT_FOUND));
        if (Boolean.TRUE.equals(r.getEnviado())) {
            throw new NegocioException("id", "Ese recordatorio ya fue publicado y no se puede eliminar.", HttpStatus.CONFLICT);
        }
        recordatorioRepository.delete(r);
    }

    /* ---------------- PUBLICAR (tarea automática) ---------------- */

    /** Revisa cada minuto si hay recordatorios que ya llegaron a su hora. */
    @Scheduled(fixedDelayString = "${recordatorios.programados.intervalo-ms:60000}", initialDelay = 20000)
    public void publicarPendientes() {
        List<RecordatorioProgramado> pendientes =
            recordatorioRepository.findByEnviadoFalseAndFechaHoraLessThanEqualOrderByFechaHoraAsc(LocalDateTime.now());
        for (RecordatorioProgramado r : pendientes) {
            try {
                publicar(r);
            } catch (NegocioException e) {
                // Ej: auth-service apagado. Queda pendiente y se reintenta en el próximo minuto.
                log.warn("Recordatorio {} pendiente: {}", r.getId(), e.getMessage());
            }
        }
    }

    /** Crea los avisos de un recordatorio y lo marca como publicado. Devuelve cuántos avisos creó. */
    @Transactional
    public int publicar(RecordatorioProgramado r) {
        Set<String> destinatarios = destinatarios(r);
        int correos = 0;
        for (String correo : destinatarios) {
            Notificacion aviso = new Notificacion();
            aviso.setCorreoDestinatario(correo);
            aviso.setTitulo(r.getTitulo());
            aviso.setMensaje(r.getMensaje());
            aviso.setTipo(TipoNotificacion.SISTEMA);
            aviso.setEnlace(r.getEnlace());
            aviso.setLeida(false);
            aviso.setCreadaPor(texto(r.getCreadoPor()).isEmpty() ? CORREO_SISTEMA : r.getCreadoPor());
            notificacionRepository.save(aviso);

            if (Boolean.TRUE.equals(r.getEnviarCorreo())) {
                try {
                    if (correoService.enviar(correo, r.getTitulo(), r.getTitulo(), r.getMensaje())) correos++;
                } catch (NegocioException e) {
                    log.warn("Recordatorio {} sin correo para {}: {}", r.getId(), correo, e.getMessage());
                }
            }
        }
        r.setEnviado(true);
        r.setFechaEnvio(LocalDateTime.now());
        r.setTotalDestinatarios(destinatarios.size());
        recordatorioRepository.save(r);
        log.info("Recordatorio {} publicado: {} avisos, {} correos", r.getId(), destinatarios.size(), correos);
        return destinatarios.size();
    }

    /** Correos que deben recibir el aviso, sin repetir. */
    Set<String> destinatarios(RecordatorioProgramado r) {
        Set<String> correos = new LinkedHashSet<>();
        if (r.getDestino() == DestinoRecordatorio.USUARIO) {
            correos.add(texto(r.getCorreoDestinatario()).toLowerCase());
            return correos;
        }
        String token = jwtUtil.generarTokenSistema("ADMIN", CORREO_SISTEMA);
        for (UsuarioResumen u : authClient.listarUsuarios(token)) {
            if (!Boolean.TRUE.equals(u.activo()) || texto(u.correo()).isEmpty()) continue;
            String rol = u.nombreRol();
            boolean incluir = switch (r.getDestino()) {
                case TODOS -> true;
                case CLIENTES -> "CLIENTE".equalsIgnoreCase(rol);
                case PERSONAL -> "ADMIN".equalsIgnoreCase(rol) || "RECEPCIONISTA".equalsIgnoreCase(rol);
                default -> false;
            };
            if (incluir) correos.add(u.correo().trim().toLowerCase());
        }
        return correos;
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.trim();
    }
}
