package com.patitas.notificacion_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.patitas.notificacion_service.config.JwtUtil;
import com.patitas.notificacion_service.model.DestinoRecordatorio;
import com.patitas.notificacion_service.model.Notificacion;
import com.patitas.notificacion_service.model.RecordatorioProgramado;
import com.patitas.notificacion_service.model.TipoNotificacion;
import com.patitas.notificacion_service.repository.NotificacionRepository;
import com.patitas.notificacion_service.repository.RecordatorioProgramadoRepository;
import com.patitas.notificacion_service.webclient.AuthClient;
import com.patitas.notificacion_service.webclient.AuthClient.RolResumen;
import com.patitas.notificacion_service.webclient.AuthClient.UsuarioResumen;

/**
 * Pruebas de los recordatorios programados desde el panel.
 * auth-service, los repositorios y el correo se simulan con Mockito.
 */
@ExtendWith(MockitoExtension.class)
class RecordatorioProgramadoServiceTest {

    @Mock private RecordatorioProgramadoRepository recordatorioRepository;
    @Mock private NotificacionRepository notificacionRepository;
    @Mock private AuthClient authClient;
    @Mock private JwtUtil jwtUtil;
    @Mock private CorreoService correoService;

    @InjectMocks private RecordatorioProgramadoService service;

    private RecordatorioProgramado datos(DestinoRecordatorio destino) {
        RecordatorioProgramado r = new RecordatorioProgramado();
        r.setTitulo("Campaña de vacunación");
        r.setMensaje("Este sábado vacunamos gratis contra la rabia.");
        r.setFechaHora(LocalDateTime.now().plusDays(1));
        r.setDestino(destino);
        return r;
    }

    private UsuarioResumen usuario(String correo, String rol, boolean activo) {
        return new UsuarioResumen(correo, "Nombre", activo, new RolResumen(rol));
    }

    @Test
    void crear_guardaElRecordatorioPendiente() {
        when(recordatorioRepository.save(any(RecordatorioProgramado.class))).thenAnswer(i -> i.getArgument(0));

        RecordatorioProgramado creado = service.crear(datos(DestinoRecordatorio.CLIENTES), "ma.calfileo@duoc.cl");

        assertEquals(false, creado.getEnviado());
        assertEquals("ma.calfileo@duoc.cl", creado.getCreadoPor());
        assertEquals(0, creado.getFechaHora().getSecond());
    }

    @Test
    void crear_conFechaPasada_lanzaError() {
        RecordatorioProgramado r = datos(DestinoRecordatorio.TODOS);
        r.setFechaHora(LocalDateTime.now().minusHours(2));

        NegocioException e = assertThrows(NegocioException.class, () -> service.crear(r, "admin@duoc.cl"));

        assertEquals("fechaHora", e.getCampo());
        verify(recordatorioRepository, never()).save(any());
    }

    @Test
    void crear_paraUnUsuarioSinCorreoValido_lanzaError() {
        RecordatorioProgramado r = datos(DestinoRecordatorio.USUARIO);
        r.setCorreoDestinatario("sin-arroba");

        NegocioException e = assertThrows(NegocioException.class, () -> service.crear(r, "admin@duoc.cl"));

        assertEquals("correoDestinatario", e.getCampo());
    }

    @Test
    void destinatarios_clientes_soloIncluyeClientesActivos() {
        when(jwtUtil.generarTokenSistema("ADMIN", "sistema@patitasfelices.cl")).thenReturn("token");
        when(authClient.listarUsuarios("token")).thenReturn(List.of(
            usuario("camila.rojas@gmail.com", "CLIENTE", true),
            usuario("inactivo@gmail.com", "CLIENTE", false),
            usuario("ma.calfileo@duoc.cl", "ADMIN", true),
            usuario("jo.medina@duoc.cl", "RECEPCIONISTA", true)));

        Set<String> correos = service.destinatarios(datos(DestinoRecordatorio.CLIENTES));

        assertEquals(Set.of("camila.rojas@gmail.com"), correos);
    }

    @Test
    void destinatarios_personal_incluyeAdminYRecepcion() {
        when(jwtUtil.generarTokenSistema("ADMIN", "sistema@patitasfelices.cl")).thenReturn("token");
        when(authClient.listarUsuarios("token")).thenReturn(List.of(
            usuario("camila.rojas@gmail.com", "CLIENTE", true),
            usuario("ma.calfileo@duoc.cl", "ADMIN", true),
            usuario("jo.medina@duoc.cl", "RECEPCIONISTA", true)));

        Set<String> correos = service.destinatarios(datos(DestinoRecordatorio.PERSONAL));

        assertEquals(Set.of("ma.calfileo@duoc.cl", "jo.medina@duoc.cl"), correos);
    }

    @Test
    void publicar_aUnUsuario_creaElAvisoEnLaCampanitaYLoMarcaEnviado() {
        RecordatorioProgramado r = datos(DestinoRecordatorio.USUARIO);
        r.setCorreoDestinatario("camila.rojas@gmail.com");
        r.setEnlace("/mis-citas");

        int total = service.publicar(r);

        ArgumentCaptor<Notificacion> aviso = ArgumentCaptor.forClass(Notificacion.class);
        verify(notificacionRepository).save(aviso.capture());
        assertEquals(1, total);
        assertEquals("camila.rojas@gmail.com", aviso.getValue().getCorreoDestinatario());
        assertEquals(TipoNotificacion.SISTEMA, aviso.getValue().getTipo());
        assertEquals("/mis-citas", aviso.getValue().getEnlace());
        assertTrue(r.getEnviado());
        assertEquals(1, r.getTotalDestinatarios());
        verify(correoService, never()).enviar(anyString(), anyString(), anyString(), anyString());
        verify(authClient, never()).listarUsuarios(anyString());
    }

    @Test
    void publicar_conCorreo_tambienEnviaElCorreo() {
        RecordatorioProgramado r = datos(DestinoRecordatorio.USUARIO);
        r.setCorreoDestinatario("camila.rojas@gmail.com");
        r.setEnviarCorreo(true);
        when(correoService.enviar(anyString(), anyString(), anyString(), anyString())).thenReturn(true);

        service.publicar(r);

        verify(correoService).enviar("camila.rojas@gmail.com", r.getTitulo(), r.getTitulo(), r.getMensaje());
    }

    @Test
    void publicarPendientes_siAuthNoResponde_quedaPendiente() {
        RecordatorioProgramado r = datos(DestinoRecordatorio.TODOS);
        r.setFechaHora(LocalDateTime.now().minusMinutes(1));
        when(recordatorioRepository.findByEnviadoFalseAndFechaHoraLessThanEqualOrderByFechaHoraAsc(any()))
            .thenReturn(List.of(r));
        when(jwtUtil.generarTokenSistema("ADMIN", "sistema@patitasfelices.cl")).thenReturn("token");
        when(authClient.listarUsuarios("token")).thenThrow(
            new NegocioException("auth-service", "No responde", HttpStatus.SERVICE_UNAVAILABLE));

        service.publicarPendientes();

        assertEquals(false, r.getEnviado());
        verify(notificacionRepository, never()).save(any());
    }

    @Test
    void eliminar_unoYaPublicado_lanzaConflicto() {
        RecordatorioProgramado r = datos(DestinoRecordatorio.TODOS);
        r.setEnviado(true);
        when(recordatorioRepository.findById(5L)).thenReturn(Optional.of(r));

        NegocioException e = assertThrows(NegocioException.class, () -> service.eliminar(5L));

        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        verify(recordatorioRepository, times(0)).delete(any());
    }

    @Test
    void eliminar_unoPendiente_loBorra() {
        RecordatorioProgramado r = datos(DestinoRecordatorio.TODOS);
        when(recordatorioRepository.findById(5L)).thenReturn(Optional.of(r));

        service.eliminar(5L);

        verify(recordatorioRepository).delete(r);
    }
}
