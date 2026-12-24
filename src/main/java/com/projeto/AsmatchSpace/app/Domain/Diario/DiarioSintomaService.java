package com.projeto.AsmatchSpace.app.Domain.Diario;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class DiarioSintomaService {

    private static final ZoneId ZONA_BR = ZoneId.of("America/Sao_Paulo");

    @Autowired
    private DiarioSintomaRepository repository;



    public DiarioSintoma cadastrar(DadosCadastroDiario dados, Cliente cliente) {
        // O app repete o envio quando não recebe a resposta: o mesmo registro não entra duas vezes
        return repository.findFirstByClienteIdAndDataAndHorarioAndTituloAndIntensidadeAndDescricao(
                        cliente.getId(), dados.data(), dados.horario(),
                        dados.titulo(), dados.intensidade(), dados.descricao())
                .orElseGet(() -> repository.save(new DiarioSintoma(dados, cliente)));
    }

    public void deletar(Long id, Cliente cliente) {
        var diario = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Diário não encontrado"));

        if (!diario.getCliente().getId().equals(cliente.getId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Você não pode excluir registros de outro usuário.");

        repository.delete(diario);
    }


    public Page<DadosListagemDiario> listar(Long clienteId, Pageable pageable) {
        return repository.findAllByClienteIdOrderByDataDescHorarioDescIdDesc(clienteId, pageable)
                .map(DadosListagemDiario::new);
    }

    public List<DiarioSintoma> buscarUltimosMeses(Long clienteId, int meses) {
        LocalDate fim = LocalDate.now(ZONA_BR);
        LocalDate inicio = fim.minusMonths(meses);
        return repository.buscarPorClienteEPeriodo(clienteId, inicio, fim);
    }
}
