package com.dilema.servicio.diseno;

final class Texto {
    private Texto() {}

    static boolean vacio(String valor) {
        if (valor == null) return true;
        String texto = valor
                .replaceAll("(?i)<\\s*br\\s*/?>", " ")
                .replaceAll("(?i)</\\s*(p|div|li|h[1-6]|blockquote)\\s*>", " ")
                .replaceAll("<[^>]*>", "")
                .replace("&nbsp;", " ")
                .replace("\u00a0", " ");
        return texto.isBlank();
    }

    static String limpio(String valor) {
        return valor == null ? "" : valor.trim();
    }
}
