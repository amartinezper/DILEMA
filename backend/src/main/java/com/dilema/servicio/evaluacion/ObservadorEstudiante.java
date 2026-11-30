package com.dilema.servicio.evaluacion;

import com.dilema.modelo.Usuario;
import com.dilema.servicio.BitacoraServicio;

/**
 * Observer (RF-27): el estudiante recibe por correo y en el sistema la nota
 * publicada y la retroalimentación general del docente.
 */
public class ObservadorEstudiante implements ObservadorNotificacion {
    private final Usuario estudiante;
    private final BitacoraServicio bitacora;

    public ObservadorEstudiante(Usuario estudiante, BitacoraServicio bitacora) {
        this.estudiante = estudiante;
        this.bitacora = bitacora;
    }

    @Override
    public void actualizar(String tipo, String mensaje, String canal) {
        String titulo = "NOTA_PUBLICADA".equals(tipo) ? "Nota del caso" : "Retroalimentación del docente";
        bitacora.avisar(estudiante, canal, titulo, mensaje);
    }
}
