package com.projeto.AsmatchSpace.app.Security;

import com.projeto.AsmatchSpace.app.exception.MuitasTentativasException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class LimitadorDeTentativasTest {

    private final RelogioDeTeste relogio = new RelogioDeTeste();
    private final LimitadorDeTentativas limitador = new LimitadorDeTentativas(relogio);

    @Test
    void bloqueiaOLoginNaDecimaPrimeiraTentativaELiberaDepoisDe15Minutos() {
        for (int i = 0; i < 10; i++) limitador.registrarTentativaDeLogin("a@x.com");
        assertThrows(MuitasTentativasException.class, () -> limitador.registrarTentativaDeLogin("a@x.com"));

        // insistir durante o bloqueio não aumenta a espera
        relogio.avancar(Duration.ofMinutes(14));
        assertThrows(MuitasTentativasException.class, () -> limitador.registrarTentativaDeLogin("a@x.com"));
        relogio.avancar(Duration.ofMinutes(1));
        assertDoesNotThrow(() -> limitador.registrarTentativaDeLogin("a@x.com"));
    }

    @Test
    void loginComSucessoZeraAContagem() {
        for (int i = 0; i < 9; i++) limitador.registrarTentativaDeLogin("a@x.com");
        limitador.registrarLoginComSucesso("a@x.com");
        for (int i = 0; i < 10; i++) limitador.registrarTentativaDeLogin("a@x.com");
    }

    @Test
    void contaPorEmailIgnorandoMaiusculasEEspacos() {
        for (int i = 0; i < 10; i++) limitador.registrarTentativaDeLogin("a@x.com");
        assertThrows(MuitasTentativasException.class, () -> limitador.registrarTentativaDeLogin(" A@X.com "));
        assertDoesNotThrow(() -> limitador.registrarTentativaDeLogin("b@x.com"));
    }

    @Test
    void permiteUmCodigoPorMinutoECincoPorHora() {
        for (int i = 0; i < 5; i++) {
            limitador.registrarPedidoDeCodigo("a@x.com");
            assertThrows(MuitasTentativasException.class, () -> limitador.registrarPedidoDeCodigo("a@x.com"));
            relogio.avancar(Duration.ofMinutes(1));
        }
        assertThrows(MuitasTentativasException.class, () -> limitador.registrarPedidoDeCodigo("a@x.com"));
        relogio.avancar(Duration.ofMinutes(55));
        assertDoesNotThrow(() -> limitador.registrarPedidoDeCodigo("a@x.com"));
    }

    @Test
    void tentativasSimultaneasNaoPassamDoLimite() throws Exception {
        var largada = new CountDownLatch(1);
        var aceitas = new AtomicInteger();
        try (var pool = Executors.newFixedThreadPool(32)) {
            for (int i = 0; i < 200; i++) {
                pool.submit(() -> {
                    largada.await();
                    limitador.registrarTentativaDeLogin("a@x.com");
                    return aceitas.incrementAndGet();
                });
            }
            largada.countDown();
            pool.shutdown();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
        assertEquals(10, aceitas.get());
    }

    @Test
    void naoGuardaChavesVencidasNemPassaDoMaximo() {
        var janela = new JanelaDeTentativas(1, Duration.ofMinutes(1), 3, relogio);
        for (int i = 0; i < 10; i++) janela.tentar("chave" + i);
        assertEquals(3, janela.totalDeChaves());

        relogio.avancar(Duration.ofMinutes(1));
        janela.tentar("nova");
        assertEquals(1, janela.totalDeChaves());
    }

    private static class RelogioDeTeste extends Clock {
        private Instant agora = Instant.parse("2026-01-01T00:00:00Z");

        void avancar(Duration tempo) { agora = agora.plus(tempo); }

        @Override public Instant instant() { return agora; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }
}
