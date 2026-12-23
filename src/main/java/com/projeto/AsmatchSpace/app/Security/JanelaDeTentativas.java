package com.projeto.AsmatchSpace.app.Security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Conta tentativas por chave dentro de uma janela de tempo, em memória.
 * Uma tentativa recusada não é registrada, então o bloqueio nunca passa da duração da janela.
 */
class JanelaDeTentativas {

    private final int limite;
    private final Duration janela;
    private final int maximoDeChaves;
    private final Clock clock;

    // Ordem de acesso: as chaves usadas há mais tempo ficam no início e são as primeiras a sair
    private final Map<String, Deque<Instant>> tentativas = new LinkedHashMap<>(16, 0.75f, true);

    JanelaDeTentativas(int limite, Duration janela, int maximoDeChaves, Clock clock) {
        this.limite = limite;
        this.janela = janela;
        this.maximoDeChaves = maximoDeChaves;
        this.clock = clock;
    }

    /** Registra a tentativa e devolve true, ou devolve false se o limite já foi atingido. */
    synchronized boolean tentar(String chave) {
        Instant agora = clock.instant();
        removerChavesVencidas(agora);

        Deque<Instant> registros = tentativas.computeIfAbsent(chave, c -> new ArrayDeque<>());
        while (!registros.isEmpty() && venceu(registros.peekFirst(), agora)) {
            registros.removeFirst();
        }
        if (registros.size() >= limite) {
            return false;
        }
        registros.addLast(agora);

        if (tentativas.size() > maximoDeChaves) {
            removerMaisAntiga();
        }
        return true;
    }

    synchronized void limpar(String chave) {
        tentativas.remove(chave);
    }

    synchronized int totalDeChaves() {
        return tentativas.size();
    }

    private boolean venceu(Instant registro, Instant agora) {
        return !registro.plus(janela).isAfter(agora);
    }

    private void removerChavesVencidas(Instant agora) {
        Iterator<Deque<Instant>> it = tentativas.values().iterator();
        while (it.hasNext() && venceu(it.next().peekLast(), agora)) {
            it.remove();
        }
    }

    private void removerMaisAntiga() {
        Iterator<String> it = tentativas.keySet().iterator();
        it.next();
        it.remove();
    }
}
