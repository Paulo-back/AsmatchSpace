package com.projeto.AsmatchSpace.app.Domain.Lembrete;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import com.projeto.AsmatchSpace.app.exception.AcessoNegadoException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ExcluirDiaTest {

    private static final LocalDate HOJE = LocalDate.now(ZoneId.of("America/Sao_Paulo"));

    private final Cliente dona = cliente(1L);
    private final List<LembreteInstancia> linhas = new ArrayList<>();
    private final LembreteService service = new LembreteService();

    /** Repositório em memória: guarda o que foi salvo e devolve tudo, inclusive os excluídos. */
    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparar() {
        var template = new LembreteTemplate(new DadosCadastroLembreteTemplate(
                "Bombinha", LocalTime.of(8, 0), HOJE.minusDays(2), null, TipoRecorrencia.DIARIA, null), dona);
        template.setId(7L);
        var templates = mock(LembreteTemplateRepository.class);
        when(templates.findAllByClienteId(1L)).thenReturn(List.of(template));

        var instancias = mock(LembreteInstanciaRepository.class);
        when(instancias.saveAll(any())).thenAnswer(i -> {
            for (LembreteInstancia nova : (List<LembreteInstancia>) i.getArgument(0)) guardar(nova);
            return i.getArgument(0);
        });
        when(instancias.save(any())).thenAnswer(i -> guardar(i.getArgument(0)));
        doAnswer(i -> linhas.remove((LembreteInstancia) i.getArgument(0))).when(instancias).delete(any());
        when(instancias.findById(any())).thenAnswer(i -> linhas.stream()
                .filter(l -> l.getId().equals(i.getArgument(0))).findFirst());
        when(instancias.findAllByTemplateIdInAndDataInstanciaBetween(any(), any(), any()))
                .thenAnswer(i -> List.copyOf(linhas));
        when(instancias.findAllByTemplateClienteIdAndDataInstanciaBetweenOrderByDataInstanciaDescHorarioEfetivoAsc(
                any(), any(), any())).thenAnswer(i -> List.copyOf(linhas));
        when(instancias.findAllByTemplateClienteIdAndDataInstancia(any(), any()))
                .thenAnswer(i -> linhas.stream().filter(l -> l.getDataInstancia().equals(i.getArgument(1))).toList());
        when(instancias.findByTemplateIdAndDataInstancia(any(), any())).thenAnswer(i -> doDia(i.getArgument(1)));

        ReflectionTestUtils.setField(service, "templateRepository", templates);
        ReflectionTestUtils.setField(service, "instanciaRepository", instancias);
    }

    private LembreteInstancia guardar(LembreteInstancia linha) {
        if (linha.getId() == null) {
            linha.setId(linhas.size() + 1L);
            linhas.add(linha);
        }
        return linha;
    }

    private Optional<LembreteInstancia> doDia(LocalDate dia) {
        return linhas.stream().filter(l -> l.getDataInstancia().equals(dia)).findFirst();
    }

    private static Cliente cliente(Long id) {
        var cliente = new Cliente();
        ReflectionTestUtils.setField(cliente, "id", id);
        return cliente;
    }

    private List<LocalDate> diasListados() {
        return service.gerarEListarInstanciasPorPeriodo(dona, 7).stream().map(DadosInstanciaDoDia::data).toList();
    }

    @Test
    void diaExcluidoNaoVoltaEOsOutrosContinuam() {
        assertEquals(3, diasListados().size());
        service.deletarInstancia(doDia(HOJE.minusDays(1)).orElseThrow().getId(), dona);

        assertEquals(List.of(HOJE.minusDays(2), HOJE), diasListados());
        assertEquals(List.of(HOJE.minusDays(2), HOJE), diasListados(), "nem na segunda listagem");
    }

    @Test
    void hojeExcluidoSomeTambemDasTarefasEDoStatusDeHoje() {
        assertEquals(1, service.gerarEListarInstanciasDeHoje(dona).size());
        assertEquals("PENDENTE", service.listarTemplates(1L).get(0).statusHoje());
        service.deletarInstancia(doDia(HOJE).orElseThrow().getId(), dona);

        assertTrue(service.gerarEListarInstanciasDeHoje(dona).isEmpty());
        assertNull(service.listarTemplates(1L).get(0).statusHoje());
    }

    @Test
    void diaExcluidoNaoPodeSerConcluidoDepois() {
        diasListados();
        Long id = doDia(HOJE).orElseThrow().getId();
        service.deletarInstancia(id, dona);
        assertThrows(RuntimeException.class,
                () -> service.atualizarStatus(id, StatusInstancia.CONCLUIDO, dona));
        assertEquals(2, diasListados().size());
    }

    @Test
    void naoExcluiODiaDeOutraPessoa() {
        diasListados();
        Long id = doDia(HOJE).orElseThrow().getId();
        assertThrows(AcessoNegadoException.class, () -> service.deletarInstancia(id, cliente(2L)));
        assertEquals(3, diasListados().size());
    }
}
