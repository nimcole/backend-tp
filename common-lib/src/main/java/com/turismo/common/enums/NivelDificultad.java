package com.turismo.common.enums;

public enum NivelDificultad {
    PRINCIPIANTE,
    INTERMEDIO,
    AVANZADO;

    /** RN-04: el nivel del participante debe ser igual o superior al exigido. */
    public boolean cumple(NivelDificultad exigido) {
        return this.ordinal() >= exigido.ordinal();
    }
}