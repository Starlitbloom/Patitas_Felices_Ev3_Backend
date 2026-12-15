package com.patitas.veterinario_service.config;

import com.patitas.veterinario_service.model.Veterinario;
import com.patitas.veterinario_service.repository.VeterinarioRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Pruebas de la carga inicial del equipo.
 * No usan MySQL: el repositorio se simula con Mockito.
 */
@ExtendWith(MockitoExtension.class)
class DataInitializerTest {

    @Mock
    private VeterinarioRepository repository;

    @InjectMocks
    private DataInitializer dataInitializer;

    // TEST 1: Con la tabla vacía se cargan los 5 integrantes del equipo
    @Test
    void cargaElEquipoSiLaTablaEstaVacia() {
        when(repository.findAll()).thenReturn(List.of());

        dataInitializer.run();

        ArgumentCaptor<Veterinario> captor = ArgumentCaptor.forClass(Veterinario.class);
        verify(repository, times(5)).save(captor.capture());
        List<Veterinario> guardados = captor.getAllValues();
        assertEquals("Dra. Fernanda Ríos", guardados.get(0).getNombre());
        assertEquals(3, guardados.stream().filter(v -> "Médico veterinario".equals(v.getCargo())).count());
        assertTrue(guardados.stream().allMatch(v -> v.getCorreo() != null && v.getHorario() != null));
    }

    // TEST 2: Si los integrantes ya existen (mismo correo) no se duplican al reiniciar
    @Test
    void noDuplicaSiYaHayDatos() {
        // Primera vez: tabla vacía, se guardan los 5
        when(repository.findAll()).thenReturn(List.of());
        dataInitializer.run();
        ArgumentCaptor<Veterinario> captor = ArgumentCaptor.forClass(Veterinario.class);
        verify(repository, times(5)).save(captor.capture());

        // Segunda vez: ya están los 5 en la base de datos
        clearInvocations(repository);
        when(repository.findAll()).thenReturn(captor.getAllValues());
        dataInitializer.run();

        verify(repository, never()).save(any(Veterinario.class));
    }
}
