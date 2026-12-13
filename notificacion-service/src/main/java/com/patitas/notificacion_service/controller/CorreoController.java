package com.patitas.notificacion_service.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.patitas.notificacion_service.service.CorreoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Canal de correo para los otros microservicios.
 * auth-service lo usa para enviar el código de recuperación de contraseña y
 * contacto-service para enviar la respuesta de un mensaje.
 */
@RestController
@RequestMapping("/api/v1/notificaciones/correo")
@RequiredArgsConstructor
@Tag(name = "Correo", description = "Envío de correos (lo usan otros microservicios)")
@SecurityRequirement(name = "bearerAuth")
public class CorreoController {

    private final CorreoService correoService;

    /** Datos del correo a enviar. */
    public record SolicitudCorreo(String para, String asunto, String titulo, String mensaje) {}

    @Operation(summary = "Enviar un correo",
        description = "Solo para el personal (ADMIN / RECEPCIONISTA) y para otros microservicios (token de SISTEMA). "
            + "Si el correo no está configurado, se simula en la consola de notificacion-service.",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
            examples = @ExampleObject(value = """
                { "para": "camila.rojas@gmail.com", "asunto": "Respuesta a tu consulta",
                  "titulo": "Respondimos tu mensaje", "mensaje": "Hola Camila, la vacuna cuesta $15.000." }"""))))
    @ApiResponse(responseCode = "200", description = "{ enviado: true } si salió por SMTP; false si se simuló o falló")
    @ApiResponse(responseCode = "400", description = "Datos inválidos", content = @Content)
    @ApiResponse(responseCode = "403", description = "Un cliente no puede enviar correos", content = @Content)
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA', 'SISTEMA')")
    @PostMapping
    public ResponseEntity<Map<String, Object>> enviar(@RequestBody SolicitudCorreo solicitud) {
        boolean enviado = correoService.enviar(solicitud.para(), solicitud.asunto(), solicitud.titulo(), solicitud.mensaje());
        return ResponseEntity.ok(Map.of(
            "enviado", enviado,
            "modo", correoService.estaHabilitado() ? "smtp" : "simulado"));
    }
}
