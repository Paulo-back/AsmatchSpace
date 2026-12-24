package com.projeto.AsmatchSpace.app.Integracao;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class LembretesTest extends ServidorDeTeste {

    private static final String DIARIA = ",\"tipoRecorrencia\":\"DIARIA\"";
    private static final int PERIODO = 40; // passa sempre por pelo menos uma virada de mês

    private Conta ana;

    @BeforeEach
    void conta() {
        ana = novaConta("ana");
    }

    /** Dias que aparecem no histórico, do mais recente para o mais antigo. */
    private List<String> dias() {
        return pedir("GET", "/lembretes/instancias?diasPassados=" + PERIODO, ana).espera(200)
                .json().findValuesAsText("data");
    }

    private static List<String> ultimosDias(LocalDate ate, int quantos) {
        return Stream.iterate(ate, d -> d.minusDays(1)).limit(quantos).map(LocalDate::toString).toList();
    }

    private Long idDoDia(LocalDate data) {
        return banco.queryForObject("SELECT id FROM lembrete_instancias WHERE data_instancia = ?", Long.class, data);
    }

    @Test
    void unicoApareceSoNoDia() {
        novoLembrete(ana, hoje().minusDays(3), "");
        assertEquals(List.of(hoje().minusDays(3).toString()), dias());
    }

    @Test
    void diarioApareceTodosOsDiasDoInicioAteHojeSemRepetir() {
        novoLembrete(ana, hoje().minusDays(35), DIARIA);
        var esperado = ultimosDias(hoje(), 36);
        assertEquals(esperado, dias());
        assertEquals(esperado, dias());
        assertEquals(36, contar("lembrete_instancias"));
    }

    @Test
    void diarioParaNaDataFinalInclusive() {
        novoLembrete(ana, hoje().minusDays(9), DIARIA + ",\"dataFim\":\"" + hoje().minusDays(5) + "\"");
        assertEquals(ultimosDias(hoje().minusDays(5), 5), dias());
    }

    @Test
    void semanalApareceNosDiasEscolhidos() {
        novoLembrete(ana, hoje().minusDays(30), ",\"tipoRecorrencia\":\"SEMANAL\",\"diasSemana\":\"1,7\"");
        assertEquals(ultimosDias(hoje(), 31).stream()
                .filter(d -> List.of(1, 7).contains(LocalDate.parse(d).getDayOfWeek().getValue())).toList(), dias());
    }

    @Test
    void lembreteFuturoAindaNaoAparece() {
        novoLembrete(ana, hoje().plusDays(1), DIARIA);
        assertEquals(List.of(), dias());
        assertEquals(1, pedir("GET", "/lembretes/templates", ana).espera(200).json().size());
    }

    @Test
    void concluirApareceEmTodasAsConsultas() {
        novoLembrete(ana, hoje(), DIARIA);
        var hoje = pedir("GET", "/lembretes/instancias/hoje", ana).espera(200).json().get(0);
        assertEquals("PENDENTE", hoje.path("status").asText());
        assertEquals("08:00:00", hoje.path("horario").asText());

        pedir("PATCH", "/lembretes/instancias/" + hoje.path("instanciaId") + "/status?status=CONCLUIDO", ana)
                .espera(204);
        assertEquals("CONCLUIDO", pedir("GET", "/lembretes/instancias/hoje", ana)
                .json().get(0).path("status").asText());
        assertEquals("CONCLUIDO", pedir("GET", "/lembretes/templates", ana)
                .json().get(0).path("statusHoje").asText());
    }

    @Test
    void excluirUmDiaNaoOTrazDeVolta() {
        novoLembrete(ana, hoje().minusDays(3), DIARIA);
        dias();
        pedir("DELETE", "/lembretes/instancias/" + idDoDia(hoje().minusDays(1)), ana).espera(204);
        assertEquals(Stream.of(0, 2, 3).map(n -> hoje().minusDays(n).toString()).toList(), dias());
    }

    @Test
    void excluirEsteEOsFuturosMantemOsAnteriores() {
        Long lembrete = novoLembrete(ana, hoje().minusDays(5), DIARIA);
        dias();
        pedir("DELETE", "/lembretes/instancias/" + idDoDia(hoje().minusDays(2)) + "/futuras", ana).espera(204);

        assertEquals(ultimosDias(hoje().minusDays(3), 3), dias());
        assertEquals(hoje().minusDays(3), banco.queryForObject(
                "SELECT data_fim FROM lembrete_templates WHERE id = ?", LocalDate.class, lembrete));
        assertEquals(0, pedir("GET", "/lembretes/instancias/hoje", ana).json().size());
    }

    @Test
    void editarMudaOHorarioDeHojeEMantemOHistorico() {
        Long lembrete = novoLembrete(ana, hoje().minusDays(1), DIARIA);
        dias();
        pedir("PUT", "/lembretes/templates/" + lembrete, ana, "{\"horario\":\"21:15:00\"}").espera(200);
        assertEquals(List.of("21:15:00", "08:00:00"),
                pedir("GET", "/lembretes/instancias?diasPassados=1", ana).json().findValuesAsText("horario"));
    }

    @Test
    void excluirOLembreteApagaOHistorico() {
        Long lembrete = novoLembrete(ana, hoje().minusDays(5), DIARIA);
        dias();
        pedir("DELETE", "/lembretes/templates/" + lembrete, ana).espera(204);
        assertEquals(0, contar("lembrete_instancias"));
        pedir("DELETE", "/lembretes/templates/" + lembrete, ana).espera(404);
    }

    // ---- Comportamento a rever: registrado como é hoje, não como deveria ser ----

    @Test
    void aRever_aceitaLembreteQueNuncaVaiAparecer() {
        novoLembrete(ana, hoje().minusDays(5), ",\"tipoRecorrencia\":\"SEMANAL\"");
        novoLembrete(ana, hoje().minusDays(5), DIARIA + ",\"dataFim\":\"" + hoje().minusDays(6) + "\"");
        assertEquals(List.of(), dias());
    }
}
