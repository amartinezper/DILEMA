package com.dilema.servicio.programacion;

import com.dilema.modelo.Grupo;
import com.dilema.modelo.SesionCaso;
import com.dilema.modelo.Usuario;
import com.dilema.servicio.BitacoraServicio;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Observer (RF-21): al agendar, agregar o retirar se avisa al afectado
 * con el caso, el mensaje, la URL y el código.
 */
@Component
public class NotificadorConvocatoria {
    private final BitacoraServicio bitacora;
    private final String urlApp;

    public NotificadorConvocatoria(BitacoraServicio bitacora, @Value("${dilema.app.url:http://localhost:4200}") String urlApp) {
        this.bitacora = bitacora;
        this.urlApp = urlApp == null || urlApp.isBlank() ? "http://localhost:4200" : urlApp;
    }

    public void convocado(Usuario estudiante, SesionCaso sesion) {
        String mensaje = sesion.mensaje == null ? "" : sesion.mensaje.trim();
        boolean hayCodigo = sesion.codigo != null && !sesion.codigo.isBlank();
        String cuerpo = (mensaje.isEmpty() ? "" : mensaje + "\n\n")
                + "Caso: " + sesion.caso.nombre + "\n"
                + (hayCodigo
                ? "Código de autorización: " + sesion.codigo + "\n"
                : "El código de autorización se genera al crear la convocatoria.\n")
                + "URL: " + urlApp + "/ingreso\n"
                + "Inicio: " + sesion.inicio + "\n"
                + "Fin: " + sesion.fin
                + (sesion.lugar == null || sesion.lugar.isBlank() ? "" : "\nLugar: " + sesion.lugar);
        avisarCorreoYSistema(estudiante, "Convocatoria: " + sesion.caso.nombre, cuerpo);
    }

    public void agregadoSinSesion(Usuario estudiante, Grupo grupo) {
        bitacora.avisar(estudiante, "CORREO", "Convocatoria actualizada",
                "Fuiste agregado al espacio " + grupo.nombre
                        + ". El código de acceso se enviará cuando el docente programe la sesión. Entra en "
                        + urlApp + "/ingreso.");
    }

    public void retirado(Usuario estudiante, Grupo grupo) {
        bitacora.avisar(estudiante, "CORREO", "Cambio de convocatoria",
                "Fuiste retirado del espacio " + grupo.nombre + ".");
    }

    public void reprogramada(Usuario estudiante, SesionCaso sesion) {
        bitacora.avisar(estudiante, "CORREO", "Convocatoria actualizada: " + sesion.caso.nombre,
                "El docente cambió la programación.\nCaso: " + sesion.caso.nombre
                        + "\nCódigo: " + sesion.codigo
                        + "\nInicio: " + sesion.inicio
                        + "\nFin: " + sesion.fin
                        + (sesion.lugar == null || sesion.lugar.isBlank() ? "" : "\nLugar: " + sesion.lugar)
                        + "\nURL: " + urlApp + "/ingreso");
    }

    public void sesionIniciada(Usuario estudiante, SesionCaso sesion) {
        avisarCorreoYSistema(estudiante, "La sesión inició: " + sesion.caso.nombre,
                "El docente inició la convocatoria.\nCaso: " + sesion.caso.nombre
                        + "\nCódigo de autorización: " + sesion.codigo
                        + "\nURL: " + urlApp + "/ingreso");
    }

    public void sesionCerrada(Usuario estudiante, SesionCaso sesion) {
        bitacora.avisar(estudiante, "CORREO", "La sesión finalizó: " + sesion.caso.nombre,
                "La convocatoria de " + sesion.caso.nombre + " ya cerró.");
    }

    public void nota(Usuario estudiante, String caso, String puntaje) {
        avisarCorreoYSistema(estudiante, "Nota del caso", caso + ": " + puntaje + " / 5,0.");
    }

    public void feedback(Usuario estudiante, String comentario) {
        avisarCorreoYSistema(estudiante, "Retroalimentación del docente", comentario);
    }

    private void avisarCorreoYSistema(Usuario estudiante, String titulo, String cuerpo) {
        bitacora.avisar(estudiante, "CORREO", titulo, cuerpo);
        bitacora.avisar(estudiante, "SISTEMA", titulo, cuerpo);
    }

    public void repeticion(Usuario estudiante, SesionCaso sesion) {
        bitacora.avisar(estudiante, "CORREO", "Repetición autorizada",
                "El docente autorizó un nuevo intento de " + sesion.caso.nombre
                        + ".\nURL: " + urlApp + "/ingreso");
    }
}
