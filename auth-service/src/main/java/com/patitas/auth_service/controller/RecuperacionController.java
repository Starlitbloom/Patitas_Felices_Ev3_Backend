package com.patitas.auth_service.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.patitas.auth_service.service.RecuperacionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * "¿Olvidaste tu contraseña?" — rutas públicas (sin token).
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Recuperar contraseña", description = "Código de 6 dígitos por correo para crear una contraseña nueva")
public class RecuperacionController {

    private final RecuperacionService recuperacionService;

    @Operation(summary = "Pedir código de recuperación",
        description = "Envía un código de 6 dígitos al correo (vence en 10 minutos). "
            + "Responde lo mismo exista o no la cuenta, para no revelar qué correos están registrados.",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
            examples = @ExampleObject(value = "{ \"correo\": \"camila.rojas@gmail.com\" }"))))
    @ApiResponse(responseCode = "200", description = "Solicitud recibida")
    @ApiResponse(responseCode = "429", description = "Se pidió otro código hace menos de un minuto", content = @Content)
    @SecurityRequirements
    @PostMapping("/recuperar")
    public ResponseEntity<Map<String, String>> recuperar(@RequestBody Map<String, String> datos) {
        recuperacionService.solicitarCodigo(datos.get("correo"));
        return ResponseEntity.ok(Map.of("mensaje",
            "Si el correo está registrado, te enviamos un código de 6 dígitos. Revisa tu bandeja de entrada y la carpeta de spam."));
    }

    @Operation(summary = "Crear contraseña nueva con el código",
        description = "Valida el código (6 dígitos, máximo 5 intentos) y cambia la contraseña (4 a 10 caracteres).",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
            examples = @ExampleObject(value = "{ \"correo\": \"camila.rojas@gmail.com\", \"codigo\": \"482913\", \"password\": \"nueva123\" }"))))
    @ApiResponse(responseCode = "200", description = "Contraseña cambiada")
    @ApiResponse(responseCode = "400", description = "Código incorrecto, vencido o contraseña inválida", content = @Content)
    @SecurityRequirements
    @PostMapping("/restablecer")
    public ResponseEntity<Map<String, String>> restablecer(@RequestBody Map<String, String> datos) {
        recuperacionService.restablecer(datos.get("correo"), datos.get("codigo"), datos.get("password"));
        return ResponseEntity.ok(Map.of("mensaje", "Tu contraseña fue cambiada. Ya puedes iniciar sesión."));
    }
}
