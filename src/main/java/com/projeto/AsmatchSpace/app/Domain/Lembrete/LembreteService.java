package com.projeto.AsmatchSpace.app.Domain.Lembrete;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.Limite;
import com.projeto.AsmatchSpace.app.exception.AcessoNegadoException;
import com.projeto.AsmatchSpace.app.exception.NaoEncontradoException;
import com.projeto.AsmatchSpace.app.exception.ValidacaoException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
@Transactional
@RequiredArgsConstructor
public class LembreteService {

    private static final ZoneId ZONA_BR = ZoneId.of("America/Sao_Paulo");
    private static final int DIAS_PASSADOS_MAXIMO = 365;

    private final LembreteTemplateRepository templateRepository;
    private final LembreteInstanciaRepository instanciaRepository;

    // --- Templates ---

    public LembreteTemplate cadastrarTemplate(DadosCadastroLembreteTemplate dados, Cliente cliente) {
        var template = new LembreteTemplate(dados, cliente);
        conferirSeAparece(template);
        return templateRepository.save(template);
    }

    public LembreteTemplate buscarTemplatePorId(Long id, Cliente cliente) {
        var template = templateRepository.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("Template não encontrado"));
        verificarDono(template.getCliente().getId(), cliente.getId());
        return template;
    }

    /** Edita o lembrete e leva a mudança às pendências de hoje em diante; o histórico não muda. */
    public LembreteTemplate atualizarTemplate(Long id, DadosAtualizarLembreteTemplate dados, Cliente cliente) {
        LocalDate hoje = LocalDate.now(ZONA_BR);
        var template = buscarTemplatePorId(id, cliente);
        var periodoAnterior = periodo(template);
        template.atualizar(dados, hoje);
        // Um lembrete antigo que nunca aparece ainda pode ter o título ou o horário editado
        if (!periodo(template).equals(periodoAnterior)) conferirSeAparece(template);

        for (LembreteInstancia pendente : instanciaRepository
                .findAllByTemplateIdAndStatusAndDataInstanciaGreaterThanEqual(
                        id, StatusInstancia.PENDENTE, hoje)) {
            if (template.ativoEm(pendente.getDataInstancia()))
                pendente.setHorarioEfetivo(template.getHorario());
            else
                instanciaRepository.delete(pendente);
        }
        return template;
    }

    private static List<Object> periodo(LembreteTemplate t) {
        return Arrays.asList(t.getDataInicio(), t.getDataFim(), t.getTipoRecorrencia(), t.getDiasSemana());
    }

    private static void conferirSeAparece(LembreteTemplate template) {
        String motivo = template.motivoParaNuncaAparecer();
        if (motivo != null) throw new ValidacaoException(motivo);
    }

    public void deletarTemplate(Long id, Cliente cliente) {
        var template = buscarTemplatePorId(id, cliente);
        templateRepository.delete(template);
    }

    // --- Instâncias ---

    public List<DadosInstanciaDoDia> gerarEListarInstanciasDeHoje(Cliente cliente) {
        LocalDate hoje = LocalDate.now(ZONA_BR);
        List<LembreteTemplate> templates = templateRepository.findAllByClienteId(cliente.getId());

        for (LembreteTemplate t : templates) {
            if (t.ativoEm(hoje)) {
                boolean jaExiste = instanciaRepository
                        .findByTemplateIdAndDataInstancia(t.getId(), hoje)
                        .isPresent();
                if (!jaExiste)
                    instanciaRepository.save(new LembreteInstancia(t, hoje));
            }
        }

        return instanciaRepository
                .findAllByTemplateClienteIdAndDataInstancia(cliente.getId(), hoje)
                .stream()
                .filter(LembreteService::visivel)
                .map(DadosInstanciaDoDia::new)
                .toList();
    }

    public List<DadosDetalhamentoTemplate> listarTemplates(Long clienteId) {
        LocalDate hoje = LocalDate.now(ZONA_BR);
        return templateRepository.findAllByClienteId(clienteId)
                .stream()
                .map(t -> {
                    String statusHoje = instanciaRepository
                            .findByTemplateIdAndDataInstancia(t.getId(), hoje)
                            .filter(LembreteService::visivel)
                            .map(i -> i.getStatus().name())
                            .orElse(null);
                    return new DadosDetalhamentoTemplate(t, statusHoje);
                })
                .toList();
    }

    public LembreteInstancia atualizarStatus(Long instanciaId, StatusInstancia novoStatus, Cliente cliente) {
        var instancia = buscarInstancia(instanciaId, cliente);
        instancia.setStatus(novoStatus);
        return instanciaRepository.save(instancia);
    }

    private LembreteInstancia buscarInstancia(Long instanciaId, Cliente cliente) {
        var instancia = instanciaRepository.findById(instanciaId)
                .filter(LembreteService::visivel)
                .orElseThrow(() -> new NaoEncontradoException("Instância não encontrada"));
        verificarDono(instancia.getTemplate().getCliente().getId(), cliente.getId());
        return instancia;
    }

    private static boolean visivel(LembreteInstancia instancia) {
        return instancia.getStatus() != StatusInstancia.EXCLUIDO;
    }

    private void verificarDono(Long donoId, Long clienteId) {
        if (!donoId.equals(clienteId))
            throw new AcessoNegadoException("Você não tem permissão para acessar este recurso.");
    }

    public List<DadosInstanciaDoDia> gerarEListarInstanciasPorPeriodo(
            Cliente cliente, int diasPassados) {

        // Cada dia do período pode criar uma linha por lembrete
        Limite.conferir("diasPassados", diasPassados, 0, DIAS_PASSADOS_MAXIMO);

        LocalDate hoje   = LocalDate.now(ZONA_BR);
        LocalDate inicio = hoje.minusDays(diasPassados);

        List<LembreteTemplate> templates = templateRepository.findAllByClienteId(cliente.getId());
        if (templates.isEmpty())
            return List.of();

        List<Long> templateIds = templates.stream()
                .map(LembreteTemplate::getId)
                .toList();

        // 1 query para buscar todas as instâncias já existentes no período
        List<LembreteInstancia> existentes = instanciaRepository
                .findAllByTemplateIdInAndDataInstanciaBetween(templateIds, inicio, hoje);

        // Set para checagem O(1): "templateId|data"
        java.util.Set<String> chaves = new java.util.HashSet<>();
        for (LembreteInstancia i : existentes)
            chaves.add(i.getTemplate().getId() + "|" + i.getDataInstancia());

        // Gera apenas as que faltam
        List<LembreteInstancia> novas = new ArrayList<>();
        for (LocalDate data = inicio; !data.isAfter(hoje); data = data.plusDays(1)) {
            for (LembreteTemplate t : templates) {
                if (t.ativoEm(data) && !chaves.contains(t.getId() + "|" + data)) {
                    novas.add(new LembreteInstancia(t, data));
                }
            }
        }

        if (!novas.isEmpty())
            instanciaRepository.saveAll(novas);

        return instanciaRepository
                .findAllByTemplateClienteIdAndDataInstanciaBetweenOrderByDataInstanciaDescHorarioEfetivoAsc(
                        cliente.getId(), inicio, hoje)
                .stream()
                .filter(LembreteService::visivel)
                .map(DadosInstanciaDoDia::new)
                .toList();
    }
    // Remove só um dia: a linha continua no banco, senão a próxima listagem recriaria o dia
    public void deletarInstancia(Long instanciaId, Cliente cliente) {
        var instancia = buscarInstancia(instanciaId, cliente);
        instancia.setStatus(StatusInstancia.EXCLUIDO);
        instanciaRepository.save(instancia);
    }

    // Apaga esta e todas as futuras — mantém histórico passado
    public void deletarInstanciaEFuturas(Long instanciaId, Cliente cliente) {
        var instancia = buscarInstancia(instanciaId, cliente);

        LocalDate dataCorte = instancia.getDataInstancia();
        Long templateId = instancia.getTemplate().getId();

        // Remove instâncias a partir desta data
        instanciaRepository.deleteByTemplateIdAndDataInstanciaGreaterThanEqual(templateId, dataCorte);

        // Encerra o template nesta data para não gerar mais instâncias futuras
        var template = instancia.getTemplate();
        template.setDataFim(dataCorte.minusDays(1));
        templateRepository.save(template);
    }

}