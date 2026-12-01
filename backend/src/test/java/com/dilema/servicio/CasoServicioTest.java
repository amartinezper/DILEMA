package com.dilema.servicio;

import com.dilema.dto.Contratos;
import com.dilema.modelo.Caso;
import com.dilema.modelo.Catalogo;
import com.dilema.modelo.CriterioRubrica;
import com.dilema.modelo.Escenario;
import com.dilema.modelo.Opcion;
import com.dilema.modelo.Permiso;
import com.dilema.modelo.Pregunta;
import com.dilema.modelo.Retroalimentacion;
import com.dilema.modelo.Usuario;
import com.dilema.repo.CasoRepo;
import com.dilema.repo.EscenarioPersonajeRepo;
import com.dilema.repo.ParticipacionRepo;
import com.dilema.repo.SesionRepo;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de CasoServicio. El repositorio y el EntityManager son dobles:
 * la prueba no abre base de datos. El árbol y el State se ejecutan de verdad.
 */
class CasoServicioTest {
    private CasoRepo casos;
    private EscenarioPersonajeRepo vinculos;
    private SesionRepo sesiones;
    private ParticipacionRepo participaciones;
    private CasoServicio servicio;
    private Usuario docente;

    @BeforeEach
    void preparar() {
        casos = mock(CasoRepo.class);
        vinculos = mock(EscenarioPersonajeRepo.class);
        sesiones = mock(SesionRepo.class);
        participaciones = mock(ParticipacionRepo.class);
        when(vinculos.findByCasoId(any())).thenReturn(List.of());
        when(casos.save(any())).thenAnswer(inv -> {
            Caso guardado = inv.getArgument(0);
            if (guardado.id == null) guardado.id = 9L;
            return guardado;
        });
        servicio = new CasoServicio(casos, vinculos, sesiones, participaciones,
                new ProxyOperacion(), new Mapeador(), mock(EntityManager.class));
        docente = profesor(2L, FabricaCuentas.VISUALIZAR, FabricaCuentas.EDITAR);
    }

    @Test
    @DisplayName("el listado pide solo los casos de quien consulta")
    void listarSoloLosDelDocente() {
        Caso propio = borrador("Encuadre");
        propio.id = 4L;
        when(casos.findByDocenteIdOrderByIdDesc(2L)).thenReturn(List.of(propio));

        List<Contratos.CasoResumen> lista = servicio.listar(docente);

        assertEquals(1, lista.size());
        assertEquals(4L, lista.get(0).id());
        assertEquals("BORRADOR", lista.get(0).estado());
        verify(casos).findByDocenteIdOrderByIdDesc(2L);
    }

    @Test
    @DisplayName("un estudiante no lista casos")
    void estudianteNoLista() {
        Usuario estudiante = new Usuario();
        estudiante.id = 3L;
        estudiante.rol = Catalogo.Rol.ESTUDIANTE;

        assertEquals("No tienes permiso para esta operación.",
                assertThrows(AccesoDenegado.class, () -> servicio.listar(estudiante)).getMessage());
        verify(casos, never()).findByDocenteIdOrderByIdDesc(any());
    }

    @Test
    @DisplayName("abrir el caso de otro docente se rechaza y el inexistente también")
    void propioRechazaAjenoEInexistente() {
        Caso ajeno = borrador("Ajeno");
        ajeno.id = 7L;
        ajeno.docente = profesor(8L, FabricaCuentas.EDITAR);
        when(casos.findById(7L)).thenReturn(Optional.of(ajeno));
        when(casos.findById(99L)).thenReturn(Optional.empty());

        assertEquals("Este caso pertenece a otro docente.",
                assertThrows(AccesoDenegado.class, () -> servicio.obtener(docente, 7L)).getMessage());
        assertEquals("Caso no encontrado.",
                assertThrows(NoEncontrado.class, () -> servicio.obtener(docente, 99L)).getMessage());
    }

    @Test
    @DisplayName("crear guarda el borrador y sin nombre no llega a la base")
    void crearExigeNombre() {
        Contratos.CasoVista vista = servicio.crear(docente, entrada("Encuadre"));

        assertEquals("BORRADOR", vista.estado());
        assertEquals(2L, vista.docenteId());
        assertEquals("Encuadre", vista.nombre());
        verify(casos).save(any());

        assertEquals("El borrador necesita al menos un nombre.",
                assertThrows(ReglaNegocio.class, () -> servicio.crear(docente, entrada("  "))).getMessage());
    }

    @Test
    @DisplayName("sin permiso de editar no se crea ni se publica")
    void sinEditarNoCreaNiPublica() {
        Usuario soloVer = profesor(2L, FabricaCuentas.VISUALIZAR);

        assertEquals("No tienes el permiso requerido.",
                assertThrows(AccesoDenegado.class, () -> servicio.crear(soloVer, entrada("Encuadre"))).getMessage());
        verify(casos, never()).save(any());
    }

    @Test
    @DisplayName("un caso publicado no se edita")
    void publicadoNoSeEdita() {
        Caso publicado = borrador("Encuadre");
        publicado.id = 4L;
        publicado.estado = Catalogo.EstadoCaso.PUBLICADO;
        when(casos.findById(4L)).thenReturn(Optional.of(publicado));

        ReglaNegocio error = assertThrows(ReglaNegocio.class,
                () -> servicio.actualizar(docente, 4L, entrada("Otro nombre")));

        assertEquals("Solo puedes editar un caso que esté en borrador. Si ya está publicado o archivado, no se modifica.",
                error.getMessage());
        assertEquals("Encuadre", publicado.nombre);
        verify(vinculos, never()).deleteByCasoId(any());
    }

    @Test
    @DisplayName("publicar un borrador incompleto lo deja en borrador")
    void publicarIncompletoNoCambiaElEstado() {
        Caso incompleto = borrador("Encuadre");
        incompleto.id = 4L;
        when(casos.findById(4L)).thenReturn(Optional.of(incompleto));

        ReglaNegocio error = assertThrows(ReglaNegocio.class, () -> servicio.publicar(docente, 4L));

        assertTrue(error.getMessage().startsWith("No se puede publicar el caso. "));
        assertTrue(error.getMessage().contains("Falta el desarrollo situacional."));
        assertEquals(Catalogo.EstadoCaso.BORRADOR, incompleto.estado);
        verify(casos, never()).save(incompleto);
    }

    @Test
    @DisplayName("publicar un caso completo lo deja publicado")
    void publicarCompleto() {
        Caso listo = casoTerminado();
        listo.id = 4L;
        listo.docente = docente;
        listo.estado = Catalogo.EstadoCaso.BORRADOR;
        when(casos.findById(4L)).thenReturn(Optional.of(listo));

        Contratos.CasoVista vista = servicio.publicar(docente, 4L);

        assertEquals("PUBLICADO", vista.estado());
        assertEquals(Catalogo.EstadoCaso.PUBLICADO, listo.estado);
        verify(casos).save(listo);
    }

    @Test
    @DisplayName("con sesiones no vuelve a borrador y sí se puede archivar")
    void conSesionesNoDespublicaYSiArchiva() {
        Caso publicado = casoTerminado();
        publicado.id = 4L;
        publicado.docente = docente;
        publicado.estado = Catalogo.EstadoCaso.PUBLICADO;
        when(casos.findById(4L)).thenReturn(Optional.of(publicado));
        when(sesiones.existsByCaso_Id(4L)).thenReturn(true);

        assertEquals("No puedes devolver este caso a borrador porque ya tiene sesiones o participaciones.",
                assertThrows(ReglaNegocio.class, () -> servicio.despublicar(docente, 4L)).getMessage());
        assertEquals(Catalogo.EstadoCaso.PUBLICADO, publicado.estado);

        Contratos.CasoVista vista = servicio.archivar(docente, 4L);

        assertEquals("ARCHIVADO", vista.estado());
        assertEquals(Catalogo.EstadoCaso.ARCHIVADO, publicado.estado);
    }

    @Test
    @DisplayName("la copia nace en borrador con el nombre de copia")
    void duplicarNaceEnBorrador() {
        Caso origen = borrador("Encuadre");
        origen.id = 4L;
        origen.estado = Catalogo.EstadoCaso.PUBLICADO;
        when(casos.findById(4L)).thenReturn(Optional.of(origen));

        Contratos.CasoVista vista = servicio.duplicar(docente, 4L);

        assertEquals("BORRADOR", vista.estado());
        assertEquals("Encuadre (copia)", vista.nombre());
        assertEquals(Catalogo.EstadoCaso.PUBLICADO, origen.estado);
    }

    @Test
    @DisplayName("validar devuelve los errores del árbol y no lanza")
    void validarDevuelveLosErrores() {
        List<String> errores = servicio.validar(borrador(""));

        assertTrue(errores.contains("Falta el nombre del caso."));
        assertTrue(errores.contains("El tiempo estimado debe ser mayor que cero."));
    }

    private static Contratos.CasoIn entrada(String nombre) {
        return new Contratos.CasoIn(nombre, null, null, null, null, null, null, null);
    }

    private static Usuario profesor(Long id, String... tipos) {
        Usuario usuario = new Usuario();
        usuario.id = id;
        usuario.rol = Catalogo.Rol.PROFESOR;
        for (String tipo : tipos) {
            Permiso permiso = new Permiso();
            permiso.tipo = tipo;
            usuario.permisos.add(permiso);
        }
        return usuario;
    }

    private static Caso borrador(String nombre) {
        Caso caso = new Caso();
        caso.nombre = nombre;
        caso.estado = Catalogo.EstadoCaso.BORRADOR;
        caso.docente = profesor(2L, FabricaCuentas.EDITAR);
        return caso;
    }

    private static Caso casoTerminado() {
        Opcion correcta = opcion("Presentarte", true, "Reconoce", "Consentimiento");
        Opcion incorrecta = opcion("Dar la instrucción", false, "Desplaza", "Sin permiso");
        Pregunta pregunta = new Pregunta();
        pregunta.enunciado = "¿Cómo abres?";
        pregunta.opciones.add(correcta);
        pregunta.opciones.add(incorrecta);
        CriterioRubrica criterio = new CriterioRubrica();
        criterio.pregunta = pregunta;
        criterio.criterio = "Encuadre";
        criterio.peso = new BigDecimal("5.0");
        pregunta.criterio = criterio;
        Escenario escenario = new Escenario();
        escenario.titulo = "Sala";
        escenario.contexto = "El grupo llega.";
        escenario.preguntas.add(pregunta);
        Caso caso = new Caso();
        caso.nombre = "Encuadre";
        caso.desarrolloSituacional = "La práctica empieza.";
        caso.contexto = "Aula.";
        caso.tiempoEstimadoMin = 30;
        caso.escenarios.add(escenario);
        return caso;
    }

    private static Opcion opcion(String texto, boolean correcta, String explicacion, String fundamento) {
        Opcion opcion = new Opcion();
        opcion.descripcion = texto;
        opcion.esCorrecta = correcta;
        Retroalimentacion retro = new Retroalimentacion();
        retro.opcion = opcion;
        retro.explicacion = explicacion;
        retro.fundamento = fundamento;
        opcion.retroalimentacion = retro;
        return opcion;
    }
}
