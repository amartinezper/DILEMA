package com.dilema.web;

import com.dilema.servicio.AccesoDenegado;
import com.dilema.servicio.NoEncontrado;
import com.dilema.servicio.ReglaNegocio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Traduce cada excepción de negocio al estado HTTP que ve el cliente. */
class ErroresApiTest {
    private final ErroresApi errores = new ErroresApi();

    @Test
    @DisplayName("una regla de negocio responde 400 con su mensaje")
    void reglaEs400() {
        var respuesta = errores.regla(new ReglaNegocio("El borrador necesita al menos un nombre."));

        assertEquals(HttpStatus.BAD_REQUEST, respuesta.getStatusCode());
        assertEquals("El borrador necesita al menos un nombre.", respuesta.getBody().get("mensaje"));
    }

    @Test
    @DisplayName("un acceso denegado responde 403")
    void accesoEs403() {
        var respuesta = errores.acceso(new AccesoDenegado("Este caso pertenece a otro docente."));

        assertEquals(HttpStatus.FORBIDDEN, respuesta.getStatusCode());
        assertEquals("Este caso pertenece a otro docente.", respuesta.getBody().get("mensaje"));
    }

    @Test
    @DisplayName("lo que no existe responde 404")
    void noEncontradoEs404() {
        var respuesta = errores.noEncontrado(new NoEncontrado("Caso no encontrado."));

        assertEquals(HttpStatus.NOT_FOUND, respuesta.getStatusCode());
        assertEquals("Caso no encontrado.", respuesta.getBody().get("mensaje"));
    }

    @Test
    @DisplayName("un dato mal formado responde 400 sin repetir el detalle técnico")
    void argumentoEs400() {
        var respuesta = errores.argumento(new IllegalArgumentException("no es un estado"));

        assertEquals(HttpStatus.BAD_REQUEST, respuesta.getStatusCode());
        assertEquals("El dato enviado no es válido.", respuesta.getBody().get("mensaje"));
    }
}
