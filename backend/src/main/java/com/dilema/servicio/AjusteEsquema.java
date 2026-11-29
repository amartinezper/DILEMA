package com.dilema.servicio;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

/** El código de autorización nace al iniciar; la columna puede quedar vacía hasta entonces. */
@Component
@Order(0)
public class AjusteEsquema implements CommandLineRunner {
    private final DataSource datos;

    public AjusteEsquema(DataSource datos) {
        this.datos = datos;
    }

    @Override
    public void run(String... args) {
        try (var conexion = datos.getConnection(); var sentencia = conexion.createStatement()) {
            sentencia.execute("ALTER TABLE sesion ALTER COLUMN codigo_autorizacion DROP NOT NULL");
        } catch (Exception ignorado) {
            // Si la columna ya admite nulos o el motor no soporta el ALTER, se sigue.
        }
    }
}
