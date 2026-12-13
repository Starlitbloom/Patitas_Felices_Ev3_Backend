package com.patitas.notificacion_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.patitas.notificacion_service.config.JwtUtil;
import com.patitas.notificacion_service.model.Notificacion;
import com.patitas.notificacion_service.model.TipoNotificacion;
import com.patitas.notificacion_service.repository.NotificacionRepository;
import com.patitas.notificacion_service.webclient.CitaClient;
import com.patitas.notificacion_service.webclient.CitaClient.CitaResumen;

/**
 * Pruebas de los recordatorios automáticos. cita-service, el repositorio y el
 * correo se simulan con Mockito (no se usa MySQL ni red).
 */
@ExtendWith(MockitoExtension.class)
class RecordatorioServiceTest {

    @Mock private CitaClient citaClient;
    @Mock private JwtUtil jwtUtil;
    @Mock private NotificacionRepository notificacionRepository;
    @Mock private CorreoService correoService;

    @InjectMocks private RecordatorioService recordatorioService;

    private final LocalDate manana = LocalDate.of(2026, 12, 13);

    @BeforeEach
    void configurar() {
        when(jwtUtil.generarTokenSistema("ADMIN", "sistema@patitasfelices.cl")).thenReturn("token-sistema");
    }

    private CitaResumen cita(long id, String fecha, String estado) {
        return new CitaResumen(id, "camila.rojas@gmail.com", "camila.contacto@gmail.com", "Camila Rojas",
            "Michi", "Vacunación", "Dr. Ignacio Pavez", fecha, "10:00", estado);
    }

    @Test
    void enviarRecordatorios_avisaSoloLasCitasActivasDeEseDia() {
        when(citaClient.listarCitas("token-sistema")).thenReturn(List.of(
            cita(1, "2026-12-13", "Pendiente"),
            cita(2, "2026-12-13", "Confirmada"),
            cita(3, "2026-12-13", "Cancelada"),   // cancelada: no se avisa
            cita(4, "2026-12-14", "Pendiente"))); // otro día: no se avisa
        when(notificacionRepository.existsByReferencia(anyString())).thenReturn(false);
        when(correoService.enviar(anyString(), anyString(), anyString(), anyString())).thenReturn(true);

        Map<String, Object> resultado = recordatorioService.enviarRecordatorios(manana);

        assertEquals(2, resultado.get("citasDelDia"));
        assertEquals(2, resultado.get("avisosCreados"));
        assertEquals(2, resultado.get("correosEnviados"));
        verify(notificacionRepository, times(2)).save(any(Notificacion.class));
    }

    @Test
    void enviarRecordatorios_creaElAvisoEnLaCampanitaYElCorreo() {
        when(citaClient.listarCitas("token-sistema")).thenReturn(List.of(cita(7, "2026-12-13", "Confirmada")));
        when(notificacionRepository.existsByReferencia("recordatorio-cita-7-2026-12-13")).thenReturn(false);

        recordatorioService.enviarRecordatorios(manana);

        ArgumentCaptor<Notificacion> captor = ArgumentCaptor.forClass(Notificacion.class);
        verify(notificacionRepository).save(captor.capture());
        Notificacion aviso = captor.getValue();
        assertEquals("camila.rojas@gmail.com", aviso.getCorreoDestinatario()); // cuenta del cliente
        assertEquals(TipoNotificacion.CITA, aviso.getTipo());
        assertEquals("/mis-citas", aviso.getEnlace());
        assertEquals("recordatorio-cita-7-2026-12-13", aviso.getReferencia());
        assertTrue(aviso.getMensaje().contains("10:00"));
        assertTrue(aviso.getMensaje().contains("Michi"));

        // El correo va al correo de contacto que dejó en la cita
        verify(correoService).enviar(eq("camila.contacto@gmail.com"), anyString(), anyString(), anyString());
    }

    @Test
    void enviarRecordatorios_noRepiteUnAvisoYaEnviado() {
        when(citaClient.listarCitas("token-sistema")).thenReturn(List.of(cita(7, "2026-12-13", "Pendiente")));
        when(notificacionRepository.existsByReferencia("recordatorio-cita-7-2026-12-13")).thenReturn(true);

        Map<String, Object> resultado = recordatorioService.enviarRecordatorios(manana);

        assertEquals(1, resultado.get("yaAvisadas"));
        assertEquals(0, resultado.get("avisosCreados"));
        verify(notificacionRepository, never()).save(any(Notificacion.class));
        verify(correoService, never()).enviar(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void enviarRecordatorios_siCitaServiceNoResponde_return503() {
        when(citaClient.listarCitas("token-sistema")).thenThrow(
            new NegocioException("cita-service", "No se pudo consultar cita-service.", HttpStatus.SERVICE_UNAVAILABLE));

        NegocioException e = assertThrows(NegocioException.class, () -> recordatorioService.enviarRecordatorios(manana));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, e.getStatus());
        verify(notificacionRepository, never()).save(any(Notificacion.class));
    }
}
