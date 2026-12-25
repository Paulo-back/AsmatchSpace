package com.projeto.AsmatchSpace.app.Domain.Lembrete;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Datas fixas, para as viradas de mês e de ano serem sempre testadas. */
class RecorrenciaTest {

    /** Dias em que o lembrete aparece entre as duas datas. */
    private static List<String> dias(String de, String ate, String inicio, String fim,
                                     TipoRecorrencia tipo, String diasSemana) {
        var lembrete = new LembreteTemplate(new DadosCadastroLembreteTemplate("Bombinha", LocalTime.of(8, 0),
                LocalDate.parse(inicio), fim == null ? null : LocalDate.parse(fim), tipo, diasSemana), null);
        return LocalDate.parse(de).datesUntil(LocalDate.parse(ate).plusDays(1))
                .filter(lembrete::ativoEm).map(LocalDate::toString).toList();
    }

    @Test
    void unicoValeSoNoDiaETambemQuandoOTipoNaoEInformado() {
        for (TipoRecorrencia tipo : new TipoRecorrencia[]{TipoRecorrencia.NENHUMA, null})
            assertEquals(List.of("2026-01-31"), dias("2026-01-01", "2026-03-31", "2026-01-31", null, tipo, null));
    }

    @Test
    void diarioPassaPorFevereiroEPelaViradaDoAno() {
        assertEquals(List.of("2026-02-27", "2026-02-28", "2026-03-01"),
                dias("2026-02-20", "2026-03-01", "2026-02-27", null, TipoRecorrencia.DIARIA, null));
        assertEquals(List.of("2028-02-28", "2028-02-29", "2028-03-01"),
                dias("2028-02-28", "2028-03-10", "2028-01-01", "2028-03-01", TipoRecorrencia.DIARIA, null));
        assertEquals(List.of("2026-12-31", "2027-01-01"),
                dias("2026-12-31", "2027-01-01", "2026-01-01", null, TipoRecorrencia.DIARIA, null));
    }

    @Test
    void semanalContaSegundaComoUmEDomingoComoSete() {
        assertEquals(List.of("2026-06-29", "2026-07-05", "2026-07-06"), // segunda, domingo, segunda
                dias("2026-06-28", "2026-07-08", "2026-06-29", null, TipoRecorrencia.SEMANAL, "1,7"));
    }

    @Test
    void semanalRespeitaInicioEFimMesmoNoMeioDaSemana() {
        // Quartas de julho de 2026: 1, 8, 15, 22 e 29
        assertEquals(List.of("2026-07-08", "2026-07-15"),
                dias("2026-07-01", "2026-07-31", "2026-07-02", "2026-07-15", TipoRecorrencia.SEMANAL, "3"));
    }

    @Test
    void semanalSemDiasNuncaAparece() {
        for (String diasSemana : new String[]{null, ""})
            assertEquals(List.of(),
                    dias("2026-07-01", "2026-07-31", "2026-07-01", null, TipoRecorrencia.SEMANAL, diasSemana));
    }

    private static final String FORA_DO_PERIODO =
            "Nenhum dos dias escolhidos cai entre o início e a data final. Mude os dias ou as datas.";

    private static String motivo(String inicio, String fim, TipoRecorrencia tipo, String diasSemana) {
        return new LembreteTemplate(new DadosCadastroLembreteTemplate("Bombinha", LocalTime.of(8, 0),
                LocalDate.parse(inicio), fim == null ? null : LocalDate.parse(fim), tipo, diasSemana), null)
                .motivoParaNuncaAparecer();
    }

    @Test
    void semanalPrecisaDeUmDosDiasDentroDoPeriodo() {
        // De quinta, 31/12, a domingo, 03/01
        assertEquals(FORA_DO_PERIODO, motivo("2026-12-31", "2027-01-03", TipoRecorrencia.SEMANAL, "1,2,3"));
        assertNull(motivo("2026-12-31", "2027-01-03", TipoRecorrencia.SEMANAL, "4")); // no início
        assertNull(motivo("2026-12-31", "2027-01-03", TipoRecorrencia.SEMANAL, "7")); // na data final
        assertNull(motivo("2026-12-31", "2027-01-03", TipoRecorrencia.SEMANAL, "1,5")); // já em 2027
        // A quarta só chega no sétimo dia
        assertEquals(FORA_DO_PERIODO, motivo("2026-12-31", "2027-01-05", TipoRecorrencia.SEMANAL, "3"));
        assertNull(motivo("2026-12-31", "2027-01-06", TipoRecorrencia.SEMANAL, "3"));
        assertNull(motivo("2026-12-31", "2027-12-31", TipoRecorrencia.SEMANAL, "3"));
    }

    @Test
    void semDataFinalOuSemDiasEscolhidosOPeriodoSempreServe() {
        assertNull(motivo("2026-12-31", null, TipoRecorrencia.SEMANAL, "3"));
        assertNull(motivo("2026-12-31", "2026-12-31", TipoRecorrencia.DIARIA, null));
        assertNull(motivo("2026-12-31", "2027-01-03", TipoRecorrencia.NENHUMA, null));
    }
}
