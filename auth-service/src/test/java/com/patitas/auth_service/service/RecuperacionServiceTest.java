package com.patitas.auth_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.patitas.auth_service.model.CodigoRecuperacion;
import com.patitas.auth_service.model.Usuario;
import com.patitas.auth_service.repository.CodigoRecuperacionRepository;
import com.patitas.auth_service.repository.UsuarioRepository;
import com.patitas.auth_service.webclient.NotificacionClient;

/**
 * Pruebas de la recuperación de contraseña (repositorios, BCrypt y correo simulados).
 */
@ExtendWith(MockitoExtension.class)
class RecuperacionServiceTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private CodigoRecuperacionRepository codigoRepository;
    @Mock private BCryptPasswordEncoder passwordEncoder;
    @Mock private NotificacionClient notificacionClient;

    @InjectMocks private RecuperacionService recuperacionService;

    private Usuario camila(boolean activo) {
        Usuario u = new Usuario();
        u.setId(4L);
        u.setNombre("Camila");
        u.setCorreo("camila.rojas@gmail.com");
        u.setPassword("$2a$10$viejo");
        u.setActivo(activo);
        return u;
    }

    private CodigoRecuperacion codigoVigente(int intentos, LocalDateTime expira) {
        CodigoRecuperacion c = new CodigoRecuperacion();
        c.setId(1L);
        c.setCorreo("camila.rojas@gmail.com");
        c.setCodigoHash("$2a$10$codigo");
        c.setCreadoEn(LocalDateTime.now().minusMinutes(2));
        c.setExpiraEn(expira);
        c.setIntentos(intentos);
        c.setUsado(false);
        return c;
    }

    /* ---------------- Pedir código ---------------- */

    @Test
    void solicitarCodigo_cuentaActiva_guardaElCodigoEncriptadoYLoEnviaPorCorreo() {
        when(usuarioRepository.findByCorreoIgnoreCase("camila.rojas@gmail.com")).thenReturn(Optional.of(camila(true)));
        when(codigoRepository.findTopByCorreoIgnoreCaseOrderByCreadoEnDesc("camila.rojas@gmail.com")).thenReturn(Optional.empty());
        when(codigoRepository.findByCorreoIgnoreCaseAndUsadoFalse("camila.rojas@gmail.com")).thenReturn(List.of());
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$codigo");

        recuperacionService.solicitarCodigo("  Camila.Rojas@gmail.com ");

        ArgumentCaptor<CodigoRecuperacion> guardado = ArgumentCaptor.forClass(CodigoRecuperacion.class);
        verify(codigoRepository).save(guardado.capture());
        assertEquals("$2a$10$codigo", guardado.getValue().getCodigoHash()); // nunca en texto plano
        assertFalse(guardado.getValue().getUsado());
        assertTrue(guardado.getValue().getExpiraEn().isAfter(LocalDateTime.now().plusMinutes(9)));

        // El correo lleva un código de 6 dígitos
        ArgumentCaptor<String> mensaje = ArgumentCaptor.forClass(String.class);
        verify(notificacionClient).enviarCorreo(eq("camila.rojas@gmail.com"), anyString(), anyString(), mensaje.capture());
        assertTrue(mensaje.getValue().matches("(?s).*\\b\\d{6}\\b.*"));
    }

    @Test
    void solicitarCodigo_correoSinCuenta_noRevelaNadaYNoEnvia() {
        when(usuarioRepository.findByCorreoIgnoreCase("nadie@gmail.com")).thenReturn(Optional.empty());

        recuperacionService.solicitarCodigo("nadie@gmail.com"); // no lanza error

        verify(codigoRepository, never()).save(any(CodigoRecuperacion.class));
        verify(notificacionClient, never()).enviarCorreo(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void solicitarCodigo_dosVecesEnMenosDeUnMinuto_return429() {
        CodigoRecuperacion reciente = codigoVigente(0, LocalDateTime.now().plusMinutes(10));
        reciente.setCreadoEn(LocalDateTime.now().minusSeconds(20));
        when(usuarioRepository.findByCorreoIgnoreCase("camila.rojas@gmail.com")).thenReturn(Optional.of(camila(true)));
        when(codigoRepository.findTopByCorreoIgnoreCaseOrderByCreadoEnDesc("camila.rojas@gmail.com")).thenReturn(Optional.of(reciente));

        NegocioException e = assertThrows(NegocioException.class,
            () -> recuperacionService.solicitarCodigo("camila.rojas@gmail.com"));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatus());
        verify(notificacionClient, never()).enviarCorreo(anyString(), anyString(), anyString(), anyString());
    }

    /* ---------------- Restablecer ---------------- */

    @Test
    void restablecer_codigoCorrecto_cambiaLaContrasenaYAnulaElCodigo() {
        CodigoRecuperacion vigente = codigoVigente(0, LocalDateTime.now().plusMinutes(8));
        Usuario usuario = camila(true);
        when(codigoRepository.findTopByCorreoIgnoreCaseAndUsadoFalseOrderByCreadoEnDesc("camila.rojas@gmail.com"))
            .thenReturn(Optional.of(vigente));
        when(passwordEncoder.matches("482913", "$2a$10$codigo")).thenReturn(true);
        when(usuarioRepository.findByCorreoIgnoreCase("camila.rojas@gmail.com")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.encode("nueva123")).thenReturn("$2a$10$nueva");

        recuperacionService.restablecer("camila.rojas@gmail.com", "482913", "nueva123");

        assertEquals("$2a$10$nueva", usuario.getPassword());
        assertTrue(vigente.getUsado());
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void restablecer_codigoIncorrecto_sumaUnIntentoYAvisaCuantosQuedan() {
        CodigoRecuperacion vigente = codigoVigente(0, LocalDateTime.now().plusMinutes(8));
        when(codigoRepository.findTopByCorreoIgnoreCaseAndUsadoFalseOrderByCreadoEnDesc("camila.rojas@gmail.com"))
            .thenReturn(Optional.of(vigente));
        when(passwordEncoder.matches("111111", "$2a$10$codigo")).thenReturn(false);

        NegocioException e = assertThrows(NegocioException.class,
            () -> recuperacionService.restablecer("camila.rojas@gmail.com", "111111", "nueva123"));

        assertEquals("codigo", e.getCampo());
        assertEquals("Código incorrecto. Te quedan 4 intentos.", e.getMessage());
        assertEquals(1, vigente.getIntentos());
        verify(codigoRepository).save(vigente);
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void restablecer_quintoIntentoIncorrecto_anulaElCodigo() {
        CodigoRecuperacion vigente = codigoVigente(4, LocalDateTime.now().plusMinutes(8));
        when(codigoRepository.findTopByCorreoIgnoreCaseAndUsadoFalseOrderByCreadoEnDesc("camila.rojas@gmail.com"))
            .thenReturn(Optional.of(vigente));
        when(passwordEncoder.matches("111111", "$2a$10$codigo")).thenReturn(false);

        assertThrows(NegocioException.class,
            () -> recuperacionService.restablecer("camila.rojas@gmail.com", "111111", "nueva123"));

        assertTrue(vigente.getUsado());
    }

    @Test
    void restablecer_codigoVencido_return400() {
        CodigoRecuperacion vencido = codigoVigente(0, LocalDateTime.now().minusMinutes(1));
        when(codigoRepository.findTopByCorreoIgnoreCaseAndUsadoFalseOrderByCreadoEnDesc("camila.rojas@gmail.com"))
            .thenReturn(Optional.of(vencido));

        NegocioException e = assertThrows(NegocioException.class,
            () -> recuperacionService.restablecer("camila.rojas@gmail.com", "482913", "nueva123"));

        assertEquals("El código venció. Pide uno nuevo.", e.getMessage());
        assertTrue(vencido.getUsado());
    }

    @Test
    void restablecer_codigoConLetras_return400SinConsultarLaBase() {
        NegocioException e = assertThrows(NegocioException.class,
            () -> recuperacionService.restablecer("camila.rojas@gmail.com", "12ab56", "nueva123"));

        assertEquals("codigo", e.getCampo());
        verify(codigoRepository, never()).findTopByCorreoIgnoreCaseAndUsadoFalseOrderByCreadoEnDesc(anyString());
    }

    @Test
    void restablecer_contrasenaMuyCorta_return400() {
        NegocioException e = assertThrows(NegocioException.class,
            () -> recuperacionService.restablecer("camila.rojas@gmail.com", "482913", "123"));

        assertEquals("password", e.getCampo());
    }
}
