package com.patitas.notificacion_service.model;

/**
 * A quién va dirigido un recordatorio programado desde el panel.
 */
public enum DestinoRecordatorio {
    TODOS,      // Todas las cuentas activas
    CLIENTES,   // Solo clientes
    PERSONAL,   // Administración y recepción
    USUARIO     // Una persona en particular (se indica su correo)
}
