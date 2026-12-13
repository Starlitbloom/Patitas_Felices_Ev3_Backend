package com.patitas.notificacion_service.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import io.jsonwebtoken.Claims;

/** Prueba del token de sistema que usan las tareas automáticas. */
class JwtUtilTest {

    @Test
    void generarTokenSistema_esValidoYTraeElRol() {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secreto", "PatitasFelices$2026#ClaveSecretaJWT!VeterinariaSanMarcos");

        String token = jwtUtil.generarTokenSistema("ADMIN", "sistema@patitasfelices.cl");

        assertTrue(jwtUtil.esValido(token, JwtUtil.TIPO_ACCESS));
        Claims claims = jwtUtil.leerClaims(token);
        assertEquals("sistema@patitasfelices.cl", claims.getSubject());
        assertEquals("ADMIN", claims.get("rol", String.class));
        assertTrue(claims.getExpiration().getTime() - claims.getIssuedAt().getTime() <= 120_000);
    }
}
