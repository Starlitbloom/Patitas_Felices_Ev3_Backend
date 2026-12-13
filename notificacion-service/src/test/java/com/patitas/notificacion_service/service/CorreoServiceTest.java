package com.patitas.notificacion_service.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

/**
 * Pruebas del envío de correos. No se conecta a ningún servidor:
 * JavaMailSender se simula con Mockito.
 */
class CorreoServiceTest {

    private JavaMailSender mailSender;
    private ObjectProvider<JavaMailSender> proveedor;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void configurar() {
        mailSender = mock(JavaMailSender.class);
        proveedor = mock(ObjectProvider.class);
        when(proveedor.getIfAvailable()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
    }

    @Test
    void enviar_conCorreoHabilitado_loEnviaPorSmtp() {
        CorreoService servicio = new CorreoService(proveedor, true, "Patitas Felices <no-responder@patitasfelices.cl>", "http://localhost:5173");

        boolean enviado = servicio.enviar("Camila.Rojas@gmail.com", "Recordatorio de tu cita", "¡Te esperamos!", "Mañana a las 10:00.");

        assertTrue(enviado);
        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    void enviar_conCorreoDeshabilitado_soloLoSimula() {
        CorreoService servicio = new CorreoService(proveedor, false, "no-responder@patitasfelices.cl", "http://localhost:5173");

        boolean enviado = servicio.enviar("camila.rojas@gmail.com", "Recordatorio de tu cita", null, "Mañana a las 10:00.");

        assertFalse(enviado);
        assertFalse(servicio.estaHabilitado());
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void enviar_siElServidorFalla_noLanzaErrorYDevuelveFalse() {
        doThrow(new MailSendException("Sin conexión")).when(mailSender).send(any(MimeMessage.class));
        CorreoService servicio = new CorreoService(proveedor, true, "no-responder@patitasfelices.cl", "http://localhost:5173");

        assertFalse(servicio.enviar("camila.rojas@gmail.com", "Recordatorio de tu cita", null, "Mañana a las 10:00."));
    }

    @Test
    void enviar_conCorreoInvalido_return400() {
        CorreoService servicio = new CorreoService(proveedor, true, "no-responder@patitasfelices.cl", "http://localhost:5173");

        NegocioException e = assertThrows(NegocioException.class,
            () -> servicio.enviar("camila-sin-arroba", "Recordatorio", null, "Mañana a las 10:00."));

        assertEquals("para", e.getCampo());
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void plantilla_escapaElHtmlDelMensaje() {
        CorreoService servicio = new CorreoService(proveedor, true, "no-responder@patitasfelices.cl", "http://localhost:5173");

        String html = servicio.plantilla("Hola", "<script>alert(1)</script>\nSegunda línea");

        assertFalse(html.contains("<script>"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertTrue(html.contains("<br>Segunda línea"));
    }

    @Test
    void plantilla_conEnlace_agregaBotonAlSitio() {
        CorreoService servicio = new CorreoService(proveedor, false, "no-responder@patitasfelices.cl", "http://localhost:5173/");

        String html = servicio.plantilla("Cita confirmada", "Te esperamos", "/mis-citas");

        assertTrue(html.contains("href=\"http://localhost:5173/mis-citas\""));
        assertTrue(html.contains("Ver en Patitas Felices"));
        assertFalse(servicio.plantilla("Hola", "Sin botón").contains("Ver en Patitas Felices"));
    }
}
