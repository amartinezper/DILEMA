package com.dilema.servicio.participacion;

import com.dilema.modelo.Catalogo;
import com.dilema.modelo.Participacion;

import java.time.Duration;
import java.time.LocalDateTime;

/** RF-12 y RF-23: el tiempo del estudiante y el fin de la sesión cierran el intento. */
public final class RelojParticipacion {
    private RelojParticipacion() {}

    public static boolean debeCerrar(Participacion participacion, LocalDateTime ahora) {
        if (participacion == null || !participacion.enCurso()) return false;
        if (claseCerrada(participacion)) return tiempoAgotado(participacion, ahora);
        return participacion.sesion.limiteDeIntentoAlcanzado(participacion.inicio, ahora);
    }

    public static LocalDateTime finPorLimite(Participacion participacion, LocalDateTime ahora) {
        LocalDateTime porTiempo = participacion.inicio.plusMinutes(participacion.sesion.tiempoMaxMin);
        // El fin programado ya pasó. Quien entra con la ausencia habilitada dispone del tiempo máximo, desde que empieza.
        if (claseCerrada(participacion)) return ahora.isBefore(porTiempo) ? ahora : porTiempo;
        LocalDateTime porVentana = participacion.sesion.fin;
        LocalDateTime limite = porTiempo;
        if (porVentana != null && porVentana.isBefore(limite)) limite = porVentana;
        return ahora.isBefore(limite) ? ahora : limite;
    }

    private static boolean claseCerrada(Participacion participacion) {
        return participacion.sesion != null && participacion.sesion.estado() == Catalogo.EstadoSesion.FINALIZADO;
    }

    private static boolean tiempoAgotado(Participacion participacion, LocalDateTime ahora) {
        long usados = Duration.between(participacion.inicio, ahora).getSeconds();
        return usados >= (long) participacion.sesion.tiempoMaxMin * 60L;
    }
}
