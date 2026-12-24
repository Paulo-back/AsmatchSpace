package com.projeto.AsmatchSpace.app.Domain.Diario;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.Diario.PDF.DiarioSintomaPdfBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DiarioSintomaTest {

    private static final LocalDate DIA = LocalDate.of(2026, 3, 10);
    private static final LocalTime HORA = LocalTime.of(14, 30, 5);

    private final Cliente cliente = new Cliente();

    private DiarioSintoma novo() {
        return new DiarioSintoma(new DadosCadastroDiario(DIA, HORA, "Falta de ar", "Leve", "Ao subir escada"), cliente);
    }

    private DiarioSintoma antigo() {
        return new DiarioSintoma(new DadosCadastroDiario(DIA, HORA, null, "Crise noturna", "Acordei tossindo"), cliente);
    }

    @Test
    void guardaTituloEIntensidadeSeparados() {
        var detalhe = new DadosDetalhamentoDiario(novo());
        assertEquals("Falta de ar", detalhe.titulo());
        assertEquals("Leve", detalhe.intensidade());
    }

    @Test
    void editarSemTituloMantemOQueExiste() {
        var diario = novo();
        diario.atualizarInformacoes(new DadosAtualizarDiario(DIA, HORA, null, "Intensa", "Piorou"));
        assertEquals("Falta de ar", diario.getTitulo());
        assertEquals("Intensa", diario.getIntensidade());
    }

    @Test
    void reenvioDoMesmoRegistroNaoDuplica() {
        var repository = mock(DiarioSintomaRepository.class);
        var service = new DiarioSintomaService();
        ReflectionTestUtils.setField(service, "repository", repository);
        ReflectionTestUtils.setField(cliente, "id", 1L);
        var dados = new DadosCadastroDiario(DIA, HORA, "Falta de ar", "Leve", "Ao subir escada");
        var salvo = novo();
        when(repository.save(any())).thenReturn(salvo);
        when(repository.findFirstByClienteIdAndDataAndHorarioAndTituloAndIntensidadeAndDescricao(
                1L, DIA, HORA, "Falta de ar", "Leve", "Ao subir escada"))
                .thenReturn(Optional.empty(), Optional.of(salvo));

        assertSame(salvo, service.cadastrar(dados, cliente));
        assertSame(salvo, service.cadastrar(dados, cliente));
        verify(repository, times(1)).save(any());
    }

    @Test
    void pdfMostraRegistrosNovosEAntigos() throws Exception {
        ReflectionTestUtils.setField(cliente, "nome", "Ana");
        var leitor = new PdfReader(DiarioSintomaPdfBuilder.build(List.of(novo(), antigo()), 1));
        String texto = new PdfTextExtractor(leitor).getTextFromPage(1);
        for (String esperado : new String[]{"Último mês", "Sintoma", "Falta de ar", "Leve", "Crise noturna", "14:30"})
            assertTrue(texto.contains(esperado), esperado + " em: " + texto);
    }
}
