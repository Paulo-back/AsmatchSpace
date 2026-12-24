package com.projeto.AsmatchSpace.app.Domain.Diario;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.Limite;
import com.projeto.AsmatchSpace.app.exception.AcessoNegadoException;
import com.projeto.AsmatchSpace.app.exception.NaoEncontradoException;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
@Transactional
public class DiarioSintomaService {

    private static final ZoneId ZONA_BR = ZoneId.of("America/Sao_Paulo");
    private static final int MESES_MAXIMO = 12;

    @Autowired
    private DiarioSintomaRepository repository;



    public DiarioSintoma cadastrar(DadosCadastroDiario dados, Cliente cliente) {
        // O app repete o envio quando não recebe a resposta: o mesmo registro não entra duas vezes
        return repository.findFirstByClienteIdAndDataAndHorarioAndTituloAndIntensidadeAndDescricao(
                        cliente.getId(), dados.data(), dados.horario(),
                        dados.titulo(), dados.intensidade(), dados.descricao())
                .orElseGet(() -> repository.save(new DiarioSintoma(dados, cliente)));
    }

    public DiarioSintoma atualizar(Long id, DadosAtualizarDiario dados, Cliente cliente) {
        var diario = buscarDoDono(id, cliente, "Você não pode atualizar registros de outro usuário.");
        diario.atualizarInformacoes(dados);
        return diario;
    }

    public void deletar(Long id, Cliente cliente) {
        repository.delete(buscarDoDono(id, cliente, "Você não pode excluir registros de outro usuário."));
    }

    private DiarioSintoma buscarDoDono(Long id, Cliente cliente, String recusa) {
        var diario = repository.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("Diário não encontrado"));

        if (!diario.getCliente().getId().equals(cliente.getId()))
            throw new AcessoNegadoException(recusa);
        return diario;
    }

    public Page<DadosListagemDiario> listar(Long clienteId, Pageable pageable) {
        return repository.findAllByClienteIdOrderByDataDescHorarioDescIdDesc(clienteId, pageable)
                .map(DadosListagemDiario::new);
    }

    public List<DiarioSintoma> buscarUltimosMeses(Long clienteId, int meses) {
        Limite.conferir("O período em meses", meses, 1, MESES_MAXIMO);
        LocalDate fim = LocalDate.now(ZONA_BR);
        LocalDate inicio = fim.minusMonths(meses);
        return repository.buscarPorClienteEPeriodo(clienteId, inicio, fim);
    }
}
