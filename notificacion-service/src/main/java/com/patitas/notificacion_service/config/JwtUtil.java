package com.patitas.notificacion_service.config;

import java.security.Key;
import java.util.Date;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

/**
 * Este microservicio VALIDA los tokens que entrega auth-service. Solo genera uno
 * propio para las tareas automáticas (ver generarTokenSistema).
 * Funciona porque todos los microservicios comparten la misma clave secreta
 * (jwt.secret en application.properties). Si la firma no calza o el token
 * expiró, se rechaza.
 */
@Component
public class JwtUtil {

    public static final String TIPO_ACCESS = "access";

    @Value("${jwt.secret}")
    private String secreto;

    private Key clave() {
        return Keys.hmacShaKeyFor(secreto.getBytes());
    }

    /** Lee el contenido del token. Lanza JwtException si es inválido o expiró. */
    public Claims leerClaims(String token) {
        return Jwts.parserBuilder()
            .setSigningKey(clave())
            .build()
            .parseClaimsJws(token)
            .getBody();
    }

    /**
     * Token de corta duración (2 minutos) para las tareas automáticas, que no tienen un
     * usuario con sesión detrás (ej: el recordatorio diario lee las citas de cita-service).
     * Se firma con la misma clave compartida, así el otro servicio lo acepta.
     */
    public String generarTokenSistema(String rol, String correo) {
        Date ahora = new Date();
        return Jwts.builder()
            .setSubject(correo)
            .claim("rol", rol)
            .claim("nombre", "Sistema Patitas Felices")
            .claim("tipo", TIPO_ACCESS)
            .setIssuedAt(ahora)
            .setExpiration(new Date(ahora.getTime() + 120_000))
            .signWith(clave(), SignatureAlgorithm.HS256)
            .compact();
    }

    /** true si el token es válido, no ha expirado y es del tipo esperado. */
    public boolean esValido(String token, String tipoEsperado) {
        try {
            Claims claims = leerClaims(token);
            return tipoEsperado.equals(claims.get("tipo", String.class));
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
