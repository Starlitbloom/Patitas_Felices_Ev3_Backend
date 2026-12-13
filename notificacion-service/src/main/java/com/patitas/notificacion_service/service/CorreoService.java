package com.patitas.notificacion_service.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;

/**
 * Envío de correos de Patitas Felices (spring-boot-starter-mail).
 *
 * - Con correo.habilitado=true y un servidor SMTP configurado (Gmail, Mailtrap...),
 *   el correo se envía de verdad con una plantilla HTML de la clínica.
 * - Con correo.habilitado=false (por defecto) NO se envía: se escribe en la consola
 *   como "[CORREO SIMULADO]". Así el sistema funciona igual sin configurar nada.
 *
 * Si el envío falla (sin internet, clave incorrecta...), no se cae la acción que lo
 * pidió: se registra el error y se devuelve false.
 */
@Slf4j
@Service
public class CorreoService {

    private static final String PATRON_CORREO = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$";

    private final ObjectProvider<JavaMailSender> mailSender;
    private final boolean habilitado;
    private final String remitente;
    private final String sitioUrl;

    public CorreoService(ObjectProvider<JavaMailSender> mailSender,
                         @Value("${correo.habilitado:false}") boolean habilitado,
                         @Value("${correo.remitente:Patitas Felices <no-responder@patitasfelices.cl>}") String remitente,
                         @Value("${correo.sitio-url:http://localhost:5173}") String sitioUrl) {
        this.mailSender = mailSender;
        this.habilitado = habilitado;
        this.remitente = remitente;
        this.sitioUrl = sitioUrl == null ? "" : sitioUrl.replaceAll("/+$", "");
    }

    /** true si los correos se envían de verdad; false si solo se simulan en consola. */
    public boolean estaHabilitado() {
        return habilitado && mailSender.getIfAvailable() != null;
    }

    /**
     * Envía un correo con la plantilla de la clínica.
     *
     * @return true si se envió por SMTP; false si se simuló o si el envío falló.
     * @throws NegocioException si el destinatario, el asunto o el mensaje no son válidos.
     */
    public boolean enviar(String para, String asunto, String titulo, String mensaje) {
        return enviar(para, asunto, titulo, mensaje, null);
    }

    /**
     * Igual que el anterior, con un botón "Ver en Patitas Felices" que lleva a una ruta del sitio
     * (por ejemplo "/mis-citas"). Si enlace es null o no empieza con "/", el correo va sin botón.
     */
    public boolean enviar(String para, String asunto, String titulo, String mensaje, String enlace) {
        String destino = texto(para).toLowerCase();
        if (!destino.matches(PATRON_CORREO) || destino.length() > 100) {
            throw new NegocioException("para", "El correo del destinatario no es válido.");
        }
        String asuntoLimpio = texto(asunto);
        if (asuntoLimpio.length() < 3 || asuntoLimpio.length() > 120) {
            throw new NegocioException("asunto", "El asunto debe tener entre 3 y 120 caracteres.");
        }
        String cuerpo = texto(mensaje);
        if (cuerpo.length() < 3 || cuerpo.length() > 3000) {
            throw new NegocioException("mensaje", "El mensaje debe tener entre 3 y 3000 caracteres.");
        }
        String tituloLimpio = texto(titulo).isEmpty() ? asuntoLimpio : texto(titulo);

        JavaMailSender sender = mailSender.getIfAvailable();
        if (!habilitado || sender == null) {
            log.info("[CORREO SIMULADO] Para: {} | Asunto: {}\n{}", destino, asuntoLimpio, cuerpo);
            return false;
        }

        try {
            MimeMessage correo = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(correo, "UTF-8");
            helper.setFrom(remitente);
            helper.setTo(destino);
            helper.setSubject(asuntoLimpio);
            helper.setText(plantilla(tituloLimpio, cuerpo, enlace), true);
            sender.send(correo);
            log.info("Correo enviado a {} ({})", destino, asuntoLimpio);
            return true;
        } catch (MessagingException | MailException e) {
            log.warn("No se pudo enviar el correo a {}: {}", destino, e.getMessage());
            return false;
        }
    }

    /** Plantilla HTML simple con los colores de la clínica. El texto se escapa para evitar HTML inyectado. */
    String plantilla(String titulo, String mensaje) {
        return plantilla(titulo, mensaje, null);
    }

    String plantilla(String titulo, String mensaje, String enlace) {
        String parrafos = HtmlUtils.htmlEscape(mensaje).replace("\n", "<br>");
        String boton = "";
        if (enlace != null && enlace.startsWith("/")) {
            boton = """
                  <p style="margin:22px 0 4px">
                    <a href="%s" style="background:#6c4ca0;color:#ffffff;text-decoration:none;padding:11px 20px;border-radius:999px;font-weight:bold;display:inline-block">Ver en Patitas Felices</a>
                  </p>""".formatted(HtmlUtils.htmlEscape(sitioUrl + enlace));
        }
        return """
            <div style="font-family:Arial,sans-serif;background:#faf7ff;padding:24px">
              <div style="max-width:560px;margin:auto;background:#ffffff;border-radius:16px;overflow:hidden;border:1px solid #eee">
                <div style="background:#f9c6dc;padding:18px 24px">
                  <h1 style="margin:0;font-size:20px;color:#3d2a5c">🐾 Patitas Felices</h1>
                  <p style="margin:4px 0 0;font-size:13px;color:#5b4a75">Veterinaria San Marcos · Rancagua</p>
                </div>
                <div style="padding:24px;color:#333;font-size:15px;line-height:1.5">
                  <h2 style="margin-top:0;font-size:18px;color:#3d2a5c">%s</h2>
                  <p>%s</p>%s
                </div>
                <div style="padding:14px 24px;background:#f4f1fa;font-size:12px;color:#777">
                  Este es un mensaje automático, por favor no respondas a este correo.
                </div>
              </div>
            </div>
            """.formatted(HtmlUtils.htmlEscape(titulo), parrafos, boton);
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.trim();
    }
}
