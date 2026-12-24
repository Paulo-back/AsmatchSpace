package com.projeto.AsmatchSpace.app.Integracao;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DiarioTest extends ServidorDeTeste {

    private Conta ana;

    @BeforeEach
    void conta() {
        ana = novaConta("ana");
    }

    private List<String> titulos(Conta conta, String filtro) {
        return pedir("GET", "/diario/listar" + filtro, conta).espera(200)
                .json().path("content").findValuesAsText("titulo");
    }

    @Test
    void listaSoOsPropriosRegistrosDoMaisRecenteAoMaisAntigo() {
        novoDiario(ana, hoje().minusDays(2), "Antigo");
        novoDiario(ana, hoje(), "Recente");
        novoDiario(ana, hoje().minusDays(1), "Do meio");
        novoDiario(novaConta("bia"), hoje(), "Da Bia");

        assertEquals(List.of("Recente", "Do meio", "Antigo"), titulos(ana, ""));
        assertEquals(List.of("Antigo"), titulos(ana, "?page=1&size=2"));
    }

    @Test
    void reenvioDoMesmoRegistroDevolveOQueJaExiste() {
        assertEquals(novoDiario(ana, hoje(), "Tosse"), novoDiario(ana, hoje(), "Tosse"));
        assertEquals(1, contar("diario_sintomas"));
    }

    @Test
    void editarMudaSoOsCamposEnviadosEExcluirRemove() {
        Long id = novoDiario(ana, hoje(), "Tosse");
        var editado = pedir("PUT", "/diario/atualizar/" + id, ana, "{\"intensidade\":\"Forte\"}")
                .espera(200).json();
        assertEquals("Forte", editado.path("intensidade").asText());
        assertEquals("Tosse", editado.path("titulo").asText());

        pedir("DELETE", "/diario/delete/" + id, ana).espera(204);
        pedir("DELETE", "/diario/delete/" + id, ana).espera(404);
        assertEquals(0, contar("diario_sintomas"));
    }

    @Test
    void pdfTrazSoOsRegistrosDaContaNoPeriodo() throws IOException {
        novoDiario(ana, hoje(), "RegistroRecente");
        novoDiario(ana, hoje().minusMonths(2), "RegistroAntigo");
        novoDiario(novaConta("bia"), hoje(), "RegistroDaBia");

        String umMes = textoDoPdf(1);
        assertTrue(umMes.contains("RegistroRecente"), umMes);
        assertFalse(umMes.contains("RegistroAntigo"), umMes);
        assertFalse(umMes.contains("RegistroDaBia"), umMes);
        assertTrue(textoDoPdf(3).contains("RegistroAntigo"));
    }

    private String textoDoPdf(int meses) throws IOException {
        var resposta = pedir("GET", "/relatorios/diario/" + meses, ana).espera(200).original();
        assertEquals("application/pdf", resposta.headers().firstValue("Content-Type").orElseThrow());
        var pdf = new PdfReader(resposta.body());
        var texto = new StringBuilder();
        for (int i = 1; i <= pdf.getNumberOfPages(); i++)
            texto.append(new PdfTextExtractor(pdf).getTextFromPage(i));
        return texto.toString();
    }
}
