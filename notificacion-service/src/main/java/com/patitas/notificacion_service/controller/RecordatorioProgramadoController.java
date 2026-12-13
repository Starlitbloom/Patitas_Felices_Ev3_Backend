package com.patitas.notificacion_service.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.patitas.notificacion_service.model.RecordatorioProgramado;
import com.patitas.notificacion_service.service.RecordatorioProgramadoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Recordatorios programados desde el panel (ADMIN y RECEPCIONISTA).
 * A la fecha y hora indicadas aparecen en la campanita de los destinatarios.
 */
@RestController
@RequestMapping("/api/v1/notificaciones/programados")
@RequiredArgsConstructor
@Tag(name = "Recordatorios programados", description = "Avisos que el personal deja programados para una fecha y hora")
@SecurityRequirement(name = "bearerAuth")
public class RecordatorioProgramadoController {

    private final RecordatorioProgramadoService recordatorioService;

    @Operation(summary = "Programar un recordatorio",
        description = "destino: TODOS, CLIENTES, PERSONAL o USUARIO (con correoDestinatario). "
            + "enviarCorreo = true también lo manda por correo.",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
            examples = @ExampleObject(value = """
                { "titulo": "Campaña de vacunación", "mensaje": "Este sábado vacunamos gratis contra la rabia de 10:00 a 14:00.",
                  "fechaHora": "2026-12-20T09:00:00", "destino": "CLIENTES", "enviarCorreo": false, "enlace": "/novedades" }"""))))
    @ApiResponse(responseCode = "201", description = "Recordatorio programado")
    @ApiResponse(responseCode = "400", description = "Datos inválidos (título, mensaje, fecha pasada, destino)", content = @Content)
    @ApiResponse(responseCode = "403", description = "Un cliente no puede programar recordatorios", content = @Content)
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    @PostMapping
    public ResponseEntity<RecordatorioProgramado> crear(@RequestBody RecordatorioProgramado datos, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(recordatorioService.crear(datos, auth.getName()));
    }

    @Operation(summary = "Listar recordatorios programados", description = "Pendientes y ya publicados, del más reciente al más antiguo.")
    @ApiResponse(responseCode = "200", description = "Lista de recordatorios")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    @GetMapping
    public ResponseEntity<List<RecordatorioProgramado>> listar() {
        return ResponseEntity.ok(recordatorioService.listar());
    }

    @Operation(summary = "Eliminar un recordatorio pendiente", description = "Solo si todavía no se publica.")
    @ApiResponse(responseCode = "204", description = "Eliminado")
    @ApiResponse(responseCode = "404", description = "No existe", content = @Content)
    @ApiResponse(responseCode = "409", description = "Ya fue publicado", content = @Content)
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        recordatorioService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}
