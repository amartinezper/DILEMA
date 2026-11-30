package com.dilema.servicio;

import com.dilema.dto.Contratos;
import com.dilema.modelo.Catalogo;
import com.dilema.modelo.Grupo;
import com.dilema.modelo.Permiso;
import com.dilema.modelo.SesionCaso;
import com.dilema.modelo.Usuario;
import com.dilema.repo.GrupoRepo;
import com.dilema.repo.ParticipacionRepo;
import com.dilema.repo.SesionRepo;
import com.dilema.repo.UsuarioRepo;
import com.dilema.servicio.programacion.FachadaAgendamiento;
import com.dilema.servicio.programacion.NotificadorConvocatoria;
import com.dilema.servicio.programacion.PadronConvocatoria;
import com.dilema.tiempo.Hora;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AcademiaServicioTest {
    private GrupoRepo grupos;
    private SesionRepo sesiones;
    private UsuarioRepo usuarios;
    private NotificadorConvocatoria notificador;
    private PadronConvocatoria padron;
    private FachadaAgendamiento fachada;
    private BitacoraServicio bitacora;
    private AcademiaServicio servicio;
    private Usuario docente;

    @BeforeEach
    void preparar() {
        grupos = mock(GrupoRepo.class);
        sesiones = mock(SesionRepo.class);
        usuarios = mock(UsuarioRepo.class);
        ParticipacionRepo participaciones = mock(ParticipacionRepo.class);
        ParticipacionServicio participacionServicio = mock(ParticipacionServicio.class);
        notificador = mock(NotificadorConvocatoria.class);
        padron = mock(PadronConvocatoria.class);
        fachada = mock(FachadaAgendamiento.class);
        bitacora = mock(BitacoraServicio.class);
        servicio = new AcademiaServicio(grupos, sesiones, usuarios, participaciones, participacionServicio,
                new ProxyOperacion(), bitacora, new Mapeador(), notificador, padron, fachada);
        docente = docente();
    }

    @Test
    @DisplayName("CU-03 / RF-04: crea el grupo con nombre y semestre")
    void creaGrupoConNombreYSemestre() {
        Contratos.GrupoVista vista = servicio.crearGrupo(docente, new Contratos.GrupoIn("Grupo A", "2026-I"));
        assertEquals("Grupo A", vista.nombre());
        assertEquals("2026-I", vista.espacioAcademico());
        verify(grupos).save(any());
        verify(bitacora).auditar(eq(docente), eq("CREAR_GRUPO"), eq("Grupo A"));
    }

    @Test
    @DisplayName("CU-03 / RF-04: rechaza grupo sin nombre")
    void rechazaGrupoSinNombre() {
        assertThrows(ReglaNegocio.class, () -> servicio.crearGrupo(docente, new Contratos.GrupoIn(" ", "2026-I")));
    }

    @Test
    @DisplayName("edita nombre y semestre del grupo propio")
    void editaGrupoPropio() {
        Grupo grupo = grupo();
        when(grupos.findById(8L)).thenReturn(Optional.of(grupo));
        Contratos.GrupoVista vista = servicio.editarGrupo(docente, 8L, new Contratos.GrupoIn("Grupo B", "2026-II"));
        assertEquals("Grupo B", vista.nombre());
        assertEquals("2026-II", vista.espacioAcademico());
        verify(bitacora).auditar(eq(docente), eq("EDITAR_GRUPO"), eq("Grupo B"));
    }

    @Test
    @DisplayName("borra un grupo sin convocatorias")
    void borraGrupoSinConvocatorias() {
        Grupo grupo = grupo();
        when(grupos.findById(8L)).thenReturn(Optional.of(grupo));
        when(sesiones.findByGrupo_Id(8L)).thenReturn(List.of());
        servicio.borrarGrupo(docente, 8L);
        verify(grupos).delete(grupo);
        verify(bitacora).auditar(eq(docente), eq("BORRAR_GRUPO"), eq("Grupo A"));
    }

    @Test
    @DisplayName("CU-12-P03 rechaza un correo institucional inválido")
    void rechazaCorreoInstitucionalInvalido() {
        when(grupos.findById(8L)).thenReturn(Optional.of(grupo()));
        assertEquals("Indica un correo institucional válido.",
                assertThrows(ReglaNegocio.class, () -> servicio.agregarEstudiante(docente, 8L, "ana")).getMessage());
    }

    @Test
    @DisplayName("CU-12-P04 rechaza un estudiante que ya está en el grupo")
    void rechazaEstudianteDuplicado() {
        Grupo grupo = grupo();
        Usuario existente = estudiante(9L, "ana@psicosim.edu");
        grupo.estudiantes.add(existente);
        when(grupos.findById(8L)).thenReturn(Optional.of(grupo));
        when(usuarios.findByEmailIgnoreCase("ana@psicosim.edu")).thenReturn(Optional.of(existente));
        assertEquals("El estudiante ya está en el grupo.",
                assertThrows(ReglaNegocio.class, () -> servicio.agregarEstudiante(docente, 8L, "ana@psicosim.edu")).getMessage());
    }

    @Test
    @DisplayName("CU-12-P05 rechaza el correo de un docente")
    void rechazaCorreoDeDocente() {
        when(grupos.findById(8L)).thenReturn(Optional.of(grupo()));
        when(usuarios.findByEmailIgnoreCase("docente@psicosim.edu")).thenReturn(Optional.of(docente));
        assertEquals("Ese correo pertenece a otra cuenta.",
                assertThrows(ReglaNegocio.class, () -> servicio.agregarEstudiante(docente, 8L, "docente@psicosim.edu")).getMessage());
    }

    @Test
    @DisplayName("RF-21 convoca al estudiante agregado si hay sesión abierta")
    void convocaEstudianteSiHaySesionAbierta() {
        Grupo grupo = grupo();
        when(grupos.findById(8L)).thenReturn(Optional.of(grupo));
        Usuario existente = estudiante(9L, "ana@psicosim.edu");
        when(usuarios.findByEmailIgnoreCase("ana@psicosim.edu")).thenReturn(Optional.of(existente));
        SesionCaso sesion = sesionAbierta();
        when(sesiones.findByGrupo_IdAndCierreRealIsNull(8L)).thenReturn(List.of(sesion));

        Contratos.GrupoVista vista = servicio.agregarEstudiante(docente, 8L, "ana@psicosim.edu");

        assertEquals(1, vista.estudiantes().size());
        verify(padron).incluir(sesion, existente);
        verify(notificador).convocado(existente, sesion);
        verify(notificador, never()).agregadoSinSesion(any(), any());
    }

    @Test
    @DisplayName("rechaza asignar un correo que la administración no ha dado de alta")
    void rechazaCorreoSinAlta() {
        when(grupos.findById(8L)).thenReturn(Optional.of(grupo()));
        when(usuarios.findByEmailIgnoreCase("nueva@psicosim.edu")).thenReturn(Optional.empty());
        assertEquals("Ese estudiante no está dado de alta. La administración debe matricularlo.",
                assertThrows(ReglaNegocio.class, () -> servicio.agregarEstudiante(docente, 8L, "nueva@psicosim.edu")).getMessage());
    }

    @Test
    @DisplayName("rechaza asignar una cuenta de estudiante inactiva")
    void rechazaEstudianteInactivo() {
        when(grupos.findById(8L)).thenReturn(Optional.of(grupo()));
        Usuario inactivo = estudiante(10L, "nueva@psicosim.edu");
        inactivo.activo = false;
        when(usuarios.findByEmailIgnoreCase("nueva@psicosim.edu")).thenReturn(Optional.of(inactivo));
        assertEquals("Esa cuenta de estudiante está inactiva.",
                assertThrows(ReglaNegocio.class, () -> servicio.agregarEstudiante(docente, 8L, "nueva@psicosim.edu")).getMessage());
    }

    @Test
    @DisplayName("RF-21 retira al estudiante del padrón de sesiones abiertas")
    void retiraEstudianteDelPadronDeSesionesAbiertas() {
        Grupo grupo = grupo();
        Usuario estudiante = estudiante(9L, "ana@psicosim.edu");
        grupo.estudiantes.add(estudiante);
        when(grupos.findById(8L)).thenReturn(Optional.of(grupo));
        SesionCaso sesion = sesionAbierta();
        when(sesiones.findByGrupo_IdAndCierreRealIsNull(8L)).thenReturn(List.of(sesion));

        servicio.retirarEstudiante(docente, 8L, 9L);

        verify(padron).excluir(sesion, estudiante);
        verify(notificador).retirado(estudiante, grupo);
        assertEquals(0, grupo.estudiantes.size());
    }

    @Test
    @DisplayName("RF-19 inicia y finaliza la sesión del docente")
    void iniciaYFinalizaSesionDelDocente() {
        SesionCaso sesion = sesionAbierta();
        sesion.inicioReal = null;
        sesion.codigo = null;
        when(sesiones.findById(4L)).thenReturn(Optional.of(sesion));
        when(sesiones.findByCodigoIgnoreCase(any())).thenReturn(Optional.empty());
        when(sesiones.findByGrupo_IdAndCierreRealIsNull(8L)).thenReturn(List.of());

        Contratos.SesionVista iniciada = servicio.iniciar(docente, 4L);
        assertEquals("EN_CURSO", iniciada.estado());
        assertNotNull(sesion.inicioReal);
        assertTrue(iniciada.codigo().startsWith("DL-"));

        servicio.finalizar(docente, 4L);
        assertNotNull(sesion.cierreReal);
        verify(bitacora).auditar(eq(docente), eq("INICIAR_SESION"), any());
        verify(bitacora).auditar(eq(docente), eq("FINALIZAR_SESION"), any());
    }

    @Test
    @DisplayName("al iniciar una convocatoria ya codificada avisa por correo a los convocados")
    void iniciarConCodigoExistenteAvisaALosConvocados() {
        SesionCaso sesion = sesionAbierta();
        sesion.inicioReal = null;
        Usuario convocado = estudiante(2L, "ana@psicosim.edu");
        when(sesiones.findById(4L)).thenReturn(Optional.of(sesion));
        when(padron.convocados(sesion)).thenReturn(List.of(convocado));

        servicio.iniciar(docente, 4L);

        verify(notificador).sesionIniciada(convocado, sesion);
    }

    @Test
    @DisplayName("cierra automáticamente las sesiones vencidas")
    void cierraAutomaticamenteSesionesVencidas() {
        SesionCaso sesion = sesionAbierta();
        sesion.fin = Hora.ahora().minusDays(2);
        when(sesiones.findByCierreRealIsNull()).thenReturn(List.of(sesion));
        servicio.cerrarVencidas();
        assertNotNull(sesion.cierreReal);
    }

    private Usuario docente() {
        Usuario docente = new Usuario();
        docente.id = 1L;
        docente.nombre = "Docente";
        docente.email = "docente@psicosim.edu";
        docente.rol = Catalogo.Rol.PROFESOR;
        Permiso ver = new Permiso();
        ver.tipo = FabricaCuentas.VISUALIZAR;
        Permiso espacios = new Permiso();
        espacios.tipo = FabricaCuentas.GESTIONAR_ESPACIOS;
        docente.permisos.add(ver);
        docente.permisos.add(espacios);
        return docente;
    }

    private Usuario estudiante(long id, String email) {
        Usuario estudiante = new Usuario();
        estudiante.id = id;
        estudiante.nombre = "Ana";
        estudiante.email = email;
        estudiante.rol = Catalogo.Rol.ESTUDIANTE;
        return estudiante;
    }

    private Grupo grupo() {
        Grupo grupo = new Grupo();
        grupo.id = 8L;
        grupo.nombre = "Grupo A";
        grupo.semestre = "2026-I";
        grupo.docente = docente;
        return grupo;
    }

    private SesionCaso sesionAbierta() {
        com.dilema.modelo.Caso caso = new com.dilema.modelo.Caso();
        caso.id = 5L;
        caso.nombre = "Crisis";
        caso.docente = docente;
        SesionCaso sesion = new SesionCaso();
        sesion.id = 4L;
        sesion.codigo = "DL-AB12";
        sesion.caso = caso;
        sesion.grupo = grupo();
        sesion.inicio = Hora.ahora().minusHours(1);
        sesion.fin = Hora.ahora().plusHours(1);
        sesion.inicioReal = Hora.ahora().minusMinutes(30);
        sesion.tiempoMaxMin = 40;
        sesion.toleranciaMin = 15;
        return sesion;
    }
}
