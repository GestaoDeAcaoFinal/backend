package com.av2.gestaodeacao.support;

import java.time.LocalDateTime;
import java.time.ZoneId;

/** Datas de negócio no fuso de Brasília, independentes do fuso do host/JVM. */
public final class HorarioBrasilia {
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private HorarioBrasilia() { }

    public static LocalDateTime agora() {
        return LocalDateTime.now(FUSO);
    }
}
