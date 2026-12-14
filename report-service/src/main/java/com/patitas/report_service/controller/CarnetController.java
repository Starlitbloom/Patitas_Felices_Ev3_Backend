package com.patitas.report_service.controller;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.patitas.report_service.service.CarnetService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Carnet de la mascota en PDF con QR, y el QR solo (para verlo en pantalla y escanearlo con el celular).
 * Lo puede descargar cualquier usuario con sesión: el cliente solo el de SUS mascotas
 * (lo controla mascota-service con el token reenviado) y el personal el de cualquiera.
 */
@RestController
@RequestMapping("/api/v1/reportes/carnet")
@RequiredArgsConstructor
@Tag(name = "Carnet", description = "Carnet de la mascota en PDF con código QR")
public class CarnetController {

    private final CarnetService carnetService;

    @Operation(summary = "Descargar carnet de una mascota",
        description = "PDF con los datos de la mascota, sus vacunas y un código QR con la información principal.")
    @ApiResponse(responseCode = "200", description = "PDF del carnet", content = @Content(mediaType = "application/pdf"))
    @ApiResponse(responseCode = "404", description = "La mascota no existe o no es del usuario", content = @Content)
    @GetMapping("/mascotas/{id}") // Sin "produces": así los errores igual salen en JSON
    public ResponseEntity<byte[]> descargar(@PathVariable Long id,
                                            @Parameter(hidden = true) @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
        CarnetService.Carnet carnet = carnetService.generarCarnet(id, authHeader);
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(carnet.nombreArchivo()).build().toString())
            .body(carnet.pdf());
    }

    @Operation(summary = "QR de la encuesta de una mascota",
        description = "El mismo QR del carnet, como imagen PNG en base64, y la dirección a la que lleva "
            + "(encuesta de satisfacción). Para mostrarlo en pantalla y escanearlo con el celular.")
    @ApiResponse(responseCode = "200", description = "{ url, imagen }")
    @ApiResponse(responseCode = "404", description = "La mascota no existe o no es del usuario", content = @Content)
    @GetMapping("/mascotas/{id}/qr")
    public ResponseEntity<CarnetService.QrEncuesta> qr(@PathVariable Long id,
                                                       @Parameter(hidden = true) @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
        return ResponseEntity.ok(carnetService.qrEncuesta(id, authHeader));
    }
}
