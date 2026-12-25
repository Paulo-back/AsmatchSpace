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

    // ---- Lembretes que nunca apareceriam ----

    private static final String SEM_DIA = "Escolha ao menos um dia da semana.";
    private static final String FIM_ERRADO = "A data final já passou ou é anterior ao início. Escolha outra.";

    private void recusa(String motivo, String metodo, String caminho, String corpo) {
        var antes = fotoDoBanco();
        assertEquals(motivo, pedir(metodo, caminho, ana, corpo).espera(400).mensagem());
        assertEquals(antes, fotoDoBanco());
    }

    private String corpo(String extras) {
        return "{\"titulo\":\"Bombinha\",\"horario\":\"08:00:00\",\"dataInicio\":\"" + hoje() + "\"" + extras + "}";
    }

    @Test
    void recusaCriarOQueNuncaApareceria() {
        String criar = "/lembretes/templates";
        recusa(SEM_DIA, "POST", criar, corpo(",\"tipoRecorrencia\":\"SEMANAL\""));
        recusa(SEM_DIA, "POST", criar, corpo(",\"tipoRecorrencia\":\"SEMANAL\",\"diasSemana\":\"0,8\""));
        recusa(FIM_ERRADO, "POST", criar, corpo(DIARIA + ",\"dataFim\":\"" + hoje().minusDays(1) + "\""));
        // Começar e terminar no mesmo dia vale
        pedir("POST", criar, ana, corpo(DIARIA + ",\"dataFim\":\"" + hoje() + "\"")).espera(200);
        assertEquals(List.of(hoje().toString()), dias());
    }

    @Test
    void recusaEditarParaOQueNuncaApareceria() {
        String editar = "/lembretes/templates/" + novoLembrete(ana, hoje().minusDays(2), DIARIA);
        dias();
        recusa(SEM_DIA, "PUT", editar, "{\"titulo\":\"X\",\"tipoRecorrencia\":\"SEMANAL\"}");
        recusa(FIM_ERRADO, "PUT", editar, "{\"titulo\":\"X\",\"dataFim\":\"" + hoje().minusDays(3) + "\"}");
    }

    private static final String FORA_DO_PERIODO =
            "Nenhum dos dias escolhidos cai entre o início e a data final. Mude os dias ou as datas.";

    /** Semanal só no dia da semana da data. */
    private static String semanalEm(LocalDate data) {
        return ",\"tipoRecorrencia\":\"SEMANAL\",\"diasSemana\":\"" + data.getDayOfWeek().getValue() + "\"";
    }

    private static String fim(LocalDate data) {
        return ",\"dataFim\":\"" + data + "\"";
    }

    @Test
    void recusaSemanalSemNenhumDosDiasNoPeriodo() {
        String amanha = fim(hoje().plusDays(1));
        recusa(FORA_DO_PERIODO, "POST", "/lembretes/templates", corpo(semanalEm(hoje().plusDays(2)) + amanha));

        // Em andamento, a nova repetição vale de hoje em diante
        String editar = "/lembretes/templates/" + novoLembrete(ana, hoje().minusDays(9), DIARIA + amanha);
        dias();
        recusa(FORA_DO_PERIODO, "PUT", editar, "{\"titulo\":\"X\"" + semanalEm(hoje().plusDays(2)) + "}");
        pedir("PUT", editar, ana, "{\"titulo\":\"X\"" + semanalEm(hoje().plusDays(1)) + "}").espera(200);
    }

    @Test
    void semanalQueJaApareceuPodeSerEncerradoAntes() {
        LocalDate ontem = hoje().minusDays(1);
        String editar = "/lembretes/templates/" + novoLembrete(ana, hoje().minusDays(9), semanalEm(ontem));
        dias();
        pedir("PUT", editar, ana, "{\"titulo\":\"X\"" + fim(hoje()) + "}").espera(200);
        assertEquals(List.of(ontem.toString(), ontem.minusDays(7).toString()), dias());
    }

    @Test
    void semanalAntigoSemDiaNoPeriodoAindaPodeTerOTituloEditado() {
        String semanal = semanalEm(hoje().plusDays(2));
        Long id = novoLembrete(ana, hoje(), semanal);
        banco.update("UPDATE lembrete_templates SET data_fim = ? WHERE id = ?", hoje().plusDays(1), id);
        pedir("PUT", "/lembretes/templates/" + id, ana,
                corpo(semanal + fim(hoje().plusDays(1))).replace("Bombinha", "Novo")).espera(200);
        assertEquals("Novo", pedir("GET", "/lembretes/templates", ana).json().get(0).path("titulo").asText());
    }

    @Test
    void mudarARepeticaoDeUmEncerradoPedeNovaDataFinal() {
        String editar = "/lembretes/templates/" + novoLembrete(ana, hoje().minusDays(9),
                DIARIA + ",\"dataFim\":\"" + hoje().minusDays(5) + "\"");
        String semanal = "\"tipoRecorrencia\":\"SEMANAL\",\"diasSemana\":\"1\"";
        recusa(FIM_ERRADO, "PUT", editar, "{" + semanal + "}");
        pedir("PUT", editar, ana, "{" + semanal + ",\"removerDataFim\":true}").espera(200);
    }

    @Test
    void lembreteAntigoQueNuncaApareceAindaPodeTerOTituloEditado() {
        Long id = novoLembrete(ana, hoje(), DIARIA);
        banco.update("UPDATE lembrete_templates SET data_fim = ? WHERE id = ?", hoje().minusDays(1), id);
        // O app reenvia todos os campos, mesmo os que não mudaram
        pedir("PUT", "/lembretes/templates/" + id, ana,
                corpo(DIARIA + ",\"dataFim\":\"" + hoje().minusDays(1) + "\"").replace("Bombinha", "Novo"))
                .espera(200);
        assertEquals("Novo", pedir("GET", "/lembretes/templates", ana).json().get(0).path("titulo").asText());
    }
}
