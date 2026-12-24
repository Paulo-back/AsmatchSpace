package com.projeto.AsmatchSpace.app.Domain.Lembrete;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import com.projeto.AsmatchSpace.app.exception.AcessoNegadoException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static com.projeto.AsmatchSpace.app.Domain.Lembrete.TipoRecorrencia.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EditarLembreteTest {

    private static final LocalDate HOJE = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
    private static final LocalDate INICIO = HOJE.minusDays(30);
    private static final LocalTime OITO = LocalTime.of(8, 0);
    private static final LocalTime NOVE = LocalTime.of(9, 0);

    private static LembreteTemplate lembrete(TipoRecorrencia tipo, String dias, LocalDate fim) {
        return new LembreteTemplate(
                new DadosCadastroLembreteTemplate("Bombinha", OITO, INICIO, fim, tipo, dias), cliente(1L));
    }

    private static Cliente cliente(Long id) {
        var cliente = new Cliente();
        ReflectionTestUtils.setField(cliente, "id", id);
        return cliente;
    }

    private static DadosAtualizarLembreteTemplate edicao(
            LocalTime horario, LocalDate fim, TipoRecorrencia tipo, String dias, Boolean removerFim) {
        return new DadosAtualizarLembreteTemplate("Novo", horario, INICIO, fim, tipo, dias, removerFim);
    }

    @Test
    void editarSoOTituloMantemARepeticao() {
        var fim = HOJE.plusDays(20);
        var t = lembrete(SEMANAL, "1,3,5", fim);
        t.atualizar(edicao(OITO, fim, SEMANAL, "1,3,5", null), HOJE);

        assertEquals("Novo", t.getTitulo());
        assertEquals(SEMANAL, t.getTipoRecorrencia());
        assertEquals("1,3,5", t.getDiasSemana());
        assertEquals(INICIO, t.getDataInicio());
        assertEquals(fim, t.getDataFim());
    }

    @Test
    void dataFinalSoSaiComPedidoExplicito() {
        var fim = HOJE.plusDays(20);
        var t = lembrete(DIARIA, null, fim);
        t.atualizar(edicao(OITO, null, DIARIA, null, null), HOJE);
        assertEquals(fim, t.getDataFim(), "app antigo nao envia o campo");

        t.atualizar(edicao(OITO, null, DIARIA, null, true), HOJE);
        assertNull(t.getDataFim());
        assertEquals(INICIO, t.getDataInicio());
    }

    @Test
    void novaRepeticaoValeDeHojeEmDiante() {
        var dias = lembrete(SEMANAL, "1", null);
        dias.atualizar(edicao(OITO, null, SEMANAL, "1,2,3,4,5,6,7", null), HOJE);
        assertFalse(dias.ativoEm(HOJE.minusDays(1)));
        assertTrue(dias.ativoEm(HOJE));

        var unica = lembrete(DIARIA, null, HOJE.plusDays(5));
        unica.atualizar(edicao(OITO, null, NENHUMA, null, null), HOJE);
        assertTrue(unica.ativoEm(HOJE));
        assertFalse(unica.ativoEm(HOJE.plusDays(1)));
        assertNull(unica.getDataFim());

        var reaberto = lembrete(DIARIA, null, HOJE.minusDays(10));
        reaberto.atualizar(edicao(OITO, null, DIARIA, null, true), HOJE);
        assertFalse(reaberto.ativoEm(HOJE.minusDays(1)));
        assertTrue(reaberto.ativoEm(HOJE));
    }

    @Test
    void inicioFuturoNaoEAntecipado() {
        var t = lembrete(DIARIA, null, null);
        t.atualizar(new DadosAtualizarLembreteTemplate(
                "Novo", OITO, HOJE.plusDays(3), null, SEMANAL, "1", null), HOJE);
        assertEquals(HOJE.plusDays(3), t.getDataInicio());
    }

    @Test
    void lembreteUnicoAntigoMantemAData() {
        var t = lembrete(NENHUMA, null, null);
        t.atualizar(edicao(NOVE, null, NENHUMA, null, null), HOJE);
        assertEquals(INICIO, t.getDataInicio());
    }

    @Test
    void pendenciaDeHojeRecebeOHorarioOuSaiDaLista() {
        var instancias = mock(LembreteInstanciaRepository.class);
        var t = lembrete(DIARIA, null, null);
        var service = service(instancias, t);
        var pendente = new LembreteInstancia(t, HOJE);
        when(instancias.findAllByTemplateIdAndStatusAndDataInstanciaGreaterThanEqual(
                7L, StatusInstancia.PENDENTE, HOJE)).thenReturn(List.of(pendente));

        service.atualizarTemplate(7L, edicao(NOVE, null, DIARIA, null, null), cliente(1L));
        assertEquals(NOVE, pendente.getHorarioEfetivo());
        verify(instancias, never()).delete(any());

        String amanha = String.valueOf(HOJE.plusDays(1).getDayOfWeek().getValue());
        service.atualizarTemplate(7L, edicao(NOVE, null, SEMANAL, amanha, null), cliente(1L));
        verify(instancias).delete(pendente);
    }

    @Test
    void naoEditaLembreteDeOutraPessoa() {
        var t = lembrete(DIARIA, null, null);
        var service = service(mock(LembreteInstanciaRepository.class), t);
        assertThrows(AcessoNegadoException.class, () ->
                service.atualizarTemplate(7L, edicao(NOVE, null, DIARIA, null, null), cliente(2L)));
        assertEquals(OITO, t.getHorario());
    }

    private static LembreteService service(LembreteInstanciaRepository instancias, LembreteTemplate t) {
        var templates = mock(LembreteTemplateRepository.class);
        when(templates.findById(7L)).thenReturn(Optional.of(t));
        var service = new LembreteService();
        ReflectionTestUtils.setField(service, "templateRepository", templates);
        ReflectionTestUtils.setField(service, "instanciaRepository", instancias);
        return service;
    }
}
