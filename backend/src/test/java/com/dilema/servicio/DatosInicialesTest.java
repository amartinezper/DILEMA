package com.dilema.servicio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatosInicialesTest {

    @Test
    @DisplayName("producción rechaza las claves de demostración y las que faltan")
    void produccionRechazaLasClavesDeDemostracion() {
        assertThrows(IllegalStateException.class,
                () -> DatosIniciales.exigirClavesDeProduccion("admin123", "clave-docente-real"));
        assertThrows(IllegalStateException.class,
                () -> DatosIniciales.exigirClavesDeProduccion("clave-admin-real", "docente123"));
        assertThrows(IllegalStateException.class,
                () -> DatosIniciales.exigirClavesDeProduccion("  ", "clave-docente-real"));
        assertDoesNotThrow(() -> DatosIniciales.exigirClavesDeProduccion("clave-admin-real", "clave-docente-real"));
    }

    @Test
    @DisplayName("solo DILEMA_ENTORNO=produccion cierra la cuenta de práctica")
    void soloElEntornoProduccionCierraLaPractica() {
        assertTrue(DatosIniciales.esProduccion("produccion"));
        assertTrue(DatosIniciales.esProduccion(" Produccion "));
        assertFalse(DatosIniciales.esProduccion(""));
        assertFalse(DatosIniciales.esProduccion(null));
        assertFalse(DatosIniciales.esProduccion("local"));
    }
}
