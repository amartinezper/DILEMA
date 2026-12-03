package com.dilema.web;

import com.dilema.modelo.Catalogo;
import com.dilema.modelo.Usuario;
import com.dilema.repo.UsuarioRepo;
import com.dilema.servicio.Tokens;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** El filtro deja pasar salud e ingreso y exige un Bearer vigente en el resto del API. */
class FiltroTokenTest {
    private final Tokens tokens = mock(Tokens.class);
    private final UsuarioRepo usuarios = mock(UsuarioRepo.class);
    private final FiltroToken filtro = new FiltroToken(tokens, usuarios);

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("salud e ingreso siguen sin token")
    void rutasPublicasSiguen() throws Exception {
        FilterChain salud = mock(FilterChain.class);
        filtro.doFilter(pedido("/api/salud", null), new MockHttpServletResponse(), salud);
        verify(salud).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());

        FilterChain ingreso = mock(FilterChain.class);
        filtro.doFilter(pedido("/api/auth/ingresar", null), new MockHttpServletResponse(), ingreso);
        verify(ingreso).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("sin Bearer el API responde 401 y no continúa")
    void sinBearerRechaza() throws Exception {
        FilterChain cadena = mock(FilterChain.class);
        MockHttpServletResponse respuesta = new MockHttpServletResponse();

        filtro.doFilter(pedido("/api/docente/casos", null), respuesta, cadena);

        assertEquals(401, respuesta.getStatus());
        assertEquals("{\"mensaje\":\"Inicia sesión para continuar.\"}", respuesta.getContentAsString());
        verify(cadena, never()).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("un token vigente deja al docente en la petición")
    void tokenVigenteContinua() throws Exception {
        Usuario docente = new Usuario();
        docente.id = 2L;
        docente.activo = true;
        docente.rol = Catalogo.Rol.PROFESOR;
        when(tokens.leer("abc")).thenReturn(Optional.of(2L));
        when(usuarios.findById(2L)).thenReturn(Optional.of(docente));
        FilterChain cadena = mock(FilterChain.class);
        MockHttpServletRequest pedido = pedido("/api/docente/casos", "Bearer abc");

        filtro.doFilter(pedido, new MockHttpServletResponse(), cadena);

        assertEquals(docente, FiltroToken.actual(pedido));
        assertEquals(docente, SecurityContextHolder.getContext().getAuthentication().getPrincipal());
        verify(cadena).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("un token desconocido o una cuenta inactiva responden 401")
    void tokenInvalidoOCuentaInactiva() throws Exception {
        when(tokens.leer("malo")).thenReturn(Optional.empty());
        FilterChain desconocido = mock(FilterChain.class);
        MockHttpServletResponse sinCuenta = new MockHttpServletResponse();
        filtro.doFilter(pedido("/api/docente/casos", "Bearer malo"), sinCuenta, desconocido);
        assertEquals(401, sinCuenta.getStatus());
        verify(desconocido, never()).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());

        Usuario inactivo = new Usuario();
        inactivo.id = 2L;
        inactivo.activo = false;
        inactivo.rol = Catalogo.Rol.PROFESOR;
        when(tokens.leer("viejo")).thenReturn(Optional.of(2L));
        when(usuarios.findById(2L)).thenReturn(Optional.of(inactivo));
        FilterChain cadena = mock(FilterChain.class);
        MockHttpServletRequest pedido = pedido("/api/docente/casos", "Bearer viejo");
        MockHttpServletResponse respuesta = new MockHttpServletResponse();

        filtro.doFilter(pedido, respuesta, cadena);

        assertEquals(401, respuesta.getStatus());
        assertNull(FiltroToken.actual(pedido));
        verify(cadena, never()).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    private static MockHttpServletRequest pedido(String uri, String autorizacion) {
        MockHttpServletRequest pedido = new MockHttpServletRequest();
        pedido.setRequestURI(uri);
        pedido.setMethod("GET");
        if (autorizacion != null) pedido.addHeader("Authorization", autorizacion);
        return pedido;
    }
}
