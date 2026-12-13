package com.patitas.auth_service.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.patitas.auth_service.model.CodigoRecuperacion;
import com.patitas.auth_service.model.Usuario;
import com.patitas.auth_service.repository.CodigoRecuperacionRepository;
import com.patitas.auth_service.repository.UsuarioRepository;
import com.patitas.auth_service.webclient.NotificacionClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Recuperación de contraseña con un código de 6 dígitos enviado por correo.
 *
 * Reglas de seguridad:
 * - La respuesta es la misma exista o no el correo (no revela qué correos están registrados).
 * - El código se guarda encriptado con BCrypt, vence en 10 minutos y se usa una sola vez.
 * - Máximo 5 intentos por código y 1 código por minuto por correo.
 * - Al pedir un código nuevo, los anteriores quedan anulados.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecuperacionService {

    static final int MINUTOS_VALIDEZ = 10;
    static final int MAX_INTENTOS = 5;
    static final int SEGUNDOS_ENTRE_ENVIOS = 60;

    private final UsuarioRepository usuarioRepository;
    private final CodigoRecuperacionRepository codigoRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final NotificacionClient notificacionClient;
    private final SecureRandom aleatorio = new SecureRandom();

    /** Paso 1: genera el código y lo envía por correo. */
    @Transactional
    public void solicitarCodigo(String correo) {
        String limpio = texto(correo).toLowerCase();
        if (limpio.isEmpty()) {
            throw new NegocioException("correo", "El correo es obligatorio.");
        }

        Optional<Usuario> usuario = usuarioRepository.findByCorreoIgnoreCase(limpio);
        if (usuario.isEmpty() || !Boolean.TRUE.equals(usuario.get().getActivo())) {
            // Se responde igual que si existiera: así no se puede averiguar qué correos tienen cuenta
            log.info("Recuperación pedida para un correo sin cuenta activa: {}", limpio);
            return;
        }

        LocalDateTime ahora = LocalDateTime.now();
        Optional<CodigoRecuperacion> ultimo = codigoRepository.findTopByCorreoIgnoreCaseOrderByCreadoEnDesc(limpio);
        if (ultimo.isPresent() && ultimo.get().getCreadoEn().isAfter(ahora.minusSeconds(SEGUNDOS_ENTRE_ENVIOS))) {
            throw new NegocioException("correo",
                "Ya te enviamos un código. Espera un minuto antes de pedir otro.", HttpStatus.TOO_MANY_REQUESTS);
        }

        // Los códigos anteriores dejan de servir
        List<CodigoRecuperacion> anteriores = codigoRepository.findByCorreoIgnoreCaseAndUsadoFalse(limpio);
        anteriores.forEach(c -> c.setUsado(true));
        codigoRepository.saveAll(anteriores);

        String codigo = String.format("%06d", aleatorio.nextInt(1_000_000));
        CodigoRecuperacion nuevo = new CodigoRecuperacion();
        nuevo.setCorreo(limpio);
        nuevo.setCodigoHash(passwordEncoder.encode(codigo));
        nuevo.setCreadoEn(ahora);
        nuevo.setExpiraEn(ahora.plusMinutes(MINUTOS_VALIDEZ));
        nuevo.setIntentos(0);
        nuevo.setUsado(false);
        codigoRepository.save(nuevo);

        notificacionClient.enviarCorreo(
            limpio,
            "Código para recuperar tu contraseña",
            "Recupera tu contraseña",
            "Hola " + texto(usuario.get().getNombre()) + ", tu código para crear una nueva contraseña es:\n\n"
                + codigo + "\n\nVence en " + MINUTOS_VALIDEZ + " minutos. Si tú no lo pediste, ignora este correo.");
    }

    /**
     * Paso 2: valida el código y cambia la contraseña.
     * noRollbackFor: si el código es incorrecto se guarda igual el intento antes de responder el error.
     */
    @Transactional(noRollbackFor = NegocioException.class)
    public void restablecer(String correo, String codigo, String nuevaPassword) {
        String limpio = texto(correo).toLowerCase();
        String codigoLimpio = texto(codigo);
        if (limpio.isEmpty()) {
            throw new NegocioException("correo", "El correo es obligatorio.");
        }
        if (!codigoLimpio.matches("\\d{6}")) {
            throw new NegocioException("codigo", "El código debe tener 6 dígitos.");
        }
        Validaciones.validarPassword(nuevaPassword);

        CodigoRecuperacion vigente = codigoRepository.findTopByCorreoIgnoreCaseAndUsadoFalseOrderByCreadoEnDesc(limpio)
            .orElseThrow(() -> new NegocioException("codigo", "El código no es válido o ya fue usado. Pide uno nuevo."));

        if (vigente.getExpiraEn().isBefore(LocalDateTime.now())) {
            vigente.setUsado(true);
            codigoRepository.save(vigente);
            throw new NegocioException("codigo", "El código venció. Pide uno nuevo.");
        }

        if (!passwordEncoder.matches(codigoLimpio, vigente.getCodigoHash())) {
            int intentos = vigente.getIntentos() + 1;
            vigente.setIntentos(intentos);
            int restantes = MAX_INTENTOS - intentos;
            if (restantes <= 0) {
                vigente.setUsado(true);
            }
            codigoRepository.save(vigente);
            throw new NegocioException("codigo", restantes > 0
                ? "Código incorrecto. Te quedan " + restantes + (restantes == 1 ? " intento." : " intentos.")
                : "Código incorrecto. Superaste los " + MAX_INTENTOS + " intentos: pide un código nuevo.");
        }

        Usuario usuario = usuarioRepository.findByCorreoIgnoreCase(limpio)
            .orElseThrow(() -> new NegocioException("correo", "La cuenta ya no existe."));
        usuario.setPassword(passwordEncoder.encode(nuevaPassword));
        usuarioRepository.save(usuario);

        vigente.setUsado(true);
        codigoRepository.save(vigente);
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.trim();
    }
}
