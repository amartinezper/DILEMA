package com.dilema.servicio;

import com.dilema.dto.Contratos;
import com.dilema.modelo.Catalogo;
import com.dilema.modelo.SesionCaso;
import com.dilema.modelo.Usuario;
import com.dilema.repo.ParticipacionRepo;
import com.dilema.repo.SesionEstudianteRepo;
import com.dilema.repo.SesionRepo;
import com.dilema.repo.UsuarioRepo;
import com.dilema.tiempo.Hora;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Strategy (RF-01). {@code ingresar} no elige el mecanismo: se lo pide a {@link GestorAcceso}.
 * Con código de convocatoria entra el estudiante. Sin código, docente y administración entran con clave.
 * El estudiante no tiene contraseña. Su sesión solo se abre si el caso está publicado,
 * el correo está en la convocatoria y el docente ya la inició.
 */
@Service
public class AuthServicio {
    private final UsuarioRepo usuarios;
    private final SesionRepo sesiones;
    private final ParticipacionRepo participaciones;
    private final SesionEstudianteRepo autorizados;
    private final Tokens tokens;
    private final Mapeador mapeador;
    private final PasswordEncoder cifrado;
    private final GestorAcceso gestor = new GestorAcceso();

    public AuthServicio(UsuarioRepo usuarios, SesionRepo sesiones, ParticipacionRepo participaciones,
                        SesionEstudianteRepo autorizados, Tokens tokens, Mapeador mapeador, PasswordEncoder cifrado) {
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.participaciones = participaciones;
        this.autorizados = autorizados;
        this.tokens = tokens;
        this.mapeador = mapeador;
        this.cifrado = cifrado;
    }

    @Transactional
    public Contratos.SesionAuth ingresar(Contratos.Ingreso pedido) {
        Resultado resultado = gestor.elegir(pedido).ingresar(pedido);
        String token = tokens.emitir(resultado.usuario().id);
        Long sesionId = resultado.sesion() == null ? null : resultado.sesion().id;
        return new Contratos.SesionAuth(token, mapeador.usuario(resultado.usuario()), sesionId);
    }

    @Transactional
    public Contratos.UsuarioVista actualizarPerfil(Usuario actual, Contratos.PerfilIn entrada) {
        if (entrada == null || entrada.nombre() == null || entrada.nombre().isBlank()) {
            throw new ReglaNegocio("Indica tu nombre.");
        }
        String correo = entrada.email() == null ? "" : entrada.email().trim().toLowerCase();
        if (!correo.contains("@") || correo.length() < 5) {
            throw new ReglaNegocio("Indica un correo institucional válido.");
        }
        usuarios.findByEmailIgnoreCase(correo).filter(otro -> !otro.id.equals(actual.id)).ifPresent(otro -> {
            throw new ReglaNegocio("Ya existe una cuenta con ese correo.");
        });
        actual.nombre = entrada.nombre().trim();
        actual.email = correo;
        String nueva = entrada.claveNueva() == null ? "" : entrada.claveNueva().trim();
        if (!nueva.isEmpty()) {
            if (actual.rol == Catalogo.Rol.ESTUDIANTE || actual.contrasena == null) {
                throw new ReglaNegocio("El estudiante no usa contraseña. Entra con el código de la convocatoria.");
            }
            if (entrada.claveActual() == null || !cifrado.matches(entrada.claveActual(), actual.contrasena)) {
                throw new ReglaNegocio("La contraseña actual no coincide.");
            }
            if (nueva.length() < 6) {
                throw new ReglaNegocio("La clave nueva debe tener al menos 6 caracteres.");
            }
            actual.contrasena = cifrado.encode(nueva);
        }
        usuarios.save(actual);
        return mapeador.usuario(actual);
    }

    public record Resultado(Usuario usuario, SesionCaso sesion) {}

    /**
     * Strategy (RF-01). Elige la estrategia y no valida la cuenta.
     * Hay código: estudiante. No hay código, o viene en blanco: clave.
     */
    class GestorAcceso {
        Autenticacion elegir(Contratos.Ingreso pedido) {
            if (pedido.codigoAutorizacion() != null && !pedido.codigoAutorizacion().isBlank()) {
                return new AutenticacionEstudiante();
            }
            return new AutenticacionCuenta();
        }
    }

    /** Cada estrategia devuelve la cuenta. Solo el estudiante devuelve también la sesión. */
    interface Autenticacion {
        Resultado ingresar(Contratos.Ingreso pedido);
    }

    /**
     * Strategy (RF-01). Correo institucional y código compartido. No mira la contraseña.
     * Rechaza el caso que no está publicado, la convocatoria ajena y la sesión que todavía no inició el docente.
     */
    class AutenticacionEstudiante implements Autenticacion {
        @Override
        public Resultado ingresar(Contratos.Ingreso pedido) {
            SesionCaso sesion = sesiones.findByCodigoIgnoreCase(nulo(pedido.codigoAutorizacion()))
                    .orElseThrow(() -> new ReglaNegocio("El código de autorización no corresponde a una convocatoria."));
            Usuario usuario = estudianteDeLaConvocatoria(nulo(pedido.email()).toLowerCase(), sesion);
            if (usuario == null || !autorizados.existsBySesionIdAndEstudianteId(sesion.id, usuario.id)) {
                throw new ReglaNegocio("Este código pertenece a una convocatoria en la que no estás convocado.");
            }
            if (sesion.caso.estado != Catalogo.EstadoCaso.PUBLICADO) {
                throw new ReglaNegocio("El caso de esta convocatoria no está publicado.");
            }
            if (sesion.estado() == Catalogo.EstadoSesion.SIN_INICIAR) {
                throw new ReglaNegocio("La sesión todavía no ha sido iniciada por el docente.");
            }
            var propias = participaciones.findByEstudianteIdAndSesionId(usuario.id, sesion.id);
            boolean yaParticipa = !propias.isEmpty();
            boolean cupo = autorizados.findBySesionIdAndEstudianteId(sesion.id, usuario.id)
                    .map(fila -> fila.ingresoAutorizado).orElse(false);
            if (sesion.estado() == Catalogo.EstadoSesion.FINALIZADO) {
                boolean sigueAdentro = propias.stream().anyMatch(p -> p.enCurso());
                if (sigueAdentro) return new Resultado(usuario, sesion);
                throw new ReglaNegocio("Esta convocatoria ya finalizó.");
            }
            LocalDateTime ahora = Hora.ahora();
            if (sesion.estado() == Catalogo.EstadoSesion.EN_CURSO && !yaParticipa && !cupo) {
                if (!sesion.ventanaAbierta(ahora)) {
                    throw new ReglaNegocio("Esta convocatoria ya terminó. La fecha de cierre pasó y ya no puedes entrar con este código.");
                }
                if (!sesion.permiteIngreso(ahora)) {
                    throw new ReglaNegocio("Ya pasó el tiempo que el docente dejó para entrar. Pídele que amplíe el plazo si todavía debes participar.");
                }
            }
            return new Resultado(usuario, sesion);
        }
    }

    /**
     * Strategy (RF-01). Correo y clave. Docente se guarda como PROFESOR.
     * Si el rol pedido es estudiante, o la cuenta no tiene clave, esta estrategia no lo deja entrar.
     * No abre sesión: eso solo ocurre con el código de la convocatoria.
     */
    class AutenticacionCuenta implements Autenticacion {
        @Override
        public Resultado ingresar(Contratos.Ingreso pedido) {
            if ("ESTUDIANTE".equalsIgnoreCase(rolNormalizado(pedido.rol()))) {
                throw new ReglaNegocio("El estudiante ingresa con el código de autorización de la convocatoria.");
            }
            Usuario usuario = usuarios.findByEmailIgnoreCase(nulo(pedido.email()))
                    .filter(u -> u.activo)
                    .orElseThrow(() -> new ReglaNegocio("Correo o clave incorrectos."));
            if (usuario.rol == Catalogo.Rol.ESTUDIANTE || usuario.contrasena == null) {
                throw new ReglaNegocio("El estudiante ingresa con el código de autorización de la convocatoria.");
            }
            if (pedido.clave() == null || !cifrado.matches(pedido.clave(), usuario.contrasena)) {
                throw new ReglaNegocio("Correo o clave incorrectos.");
            }
            String pedidoRol = rolNormalizado(pedido.rol());
            if (!pedidoRol.isBlank() && !usuario.rol.name().equals(pedidoRol)) {
                throw new ReglaNegocio("La cuenta no corresponde al rol seleccionado.");
            }
            return new Resultado(usuario, null);
        }
    }

    private static String rolNormalizado(String rol) {
        if (rol == null || rol.isBlank()) return "";
        return switch (rol.trim().toUpperCase()) {
            case "DOCENTE", "PROFESOR" -> "PROFESOR";
            case "ADMIN", "ADMINISTRADOR" -> "ADMIN";
            default -> rol.trim().toUpperCase();
        };
    }

    /**
     * Busca al estudiante por el correo escrito. Si no coincide al pie de la letra,
     * acepta un dominio mal escrito (p. ej. .du.co en vez de .edu.co) cuando en esa
     * convocatoria hay una sola cuenta con la misma parte local.
     */
    private Usuario estudianteDeLaConvocatoria(String email, SesionCaso sesion) {
        Usuario exacto = usuarios.findByEmailIgnoreCase(email)
                .filter(AuthServicio::estudianteActivo).orElse(null);
        if (exacto != null) return exacto;
        String corregido = email.replace(".du.co", ".edu.co");
        if (!corregido.equals(email)) {
            Usuario porDominio = usuarios.findByEmailIgnoreCase(corregido)
                    .filter(AuthServicio::estudianteActivo).orElse(null);
            if (porDominio != null) return porDominio;
        }
        if (sesion == null || sesion.id == null) return null;
        String local = parteLocal(email);
        if (local.isBlank()) return null;
        var ids = autorizados.findBySesionId(sesion.id).stream().map(fila -> fila.estudianteId).toList();
        if (ids.isEmpty()) return null;
        var coincidencias = usuarios.findAllById(ids).stream()
                .filter(AuthServicio::estudianteActivo)
                .filter(u -> parteLocal(u.email).equalsIgnoreCase(local))
                .toList();
        return coincidencias.size() == 1 ? coincidencias.get(0) : null;
    }

    private static boolean estudianteActivo(Usuario usuario) {
        return usuario != null && usuario.activo && usuario.rol == Catalogo.Rol.ESTUDIANTE;
    }

    private static String parteLocal(String email) {
        if (email == null) return "";
        int arroba = email.indexOf('@');
        return arroba <= 0 ? email : email.substring(0, arroba);
    }

    private static String nulo(String valor) {
        return valor == null ? "" : valor.trim();
    }
}
