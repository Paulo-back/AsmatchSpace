package com.projeto.AsmatchSpace.app.Domain.CadastroUsuario;

import com.projeto.AsmatchSpace.app.Domain.CpfUtil;
import com.projeto.AsmatchSpace.app.Domain.CpfValidator;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import com.projeto.AsmatchSpace.app.Domain.Usuario.UsuarioRepository;
import com.projeto.AsmatchSpace.app.exception.ConflitoException;
import com.projeto.AsmatchSpace.app.exception.NaoEncontradoException;
import com.projeto.AsmatchSpace.app.exception.ValidacaoException;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

@Service
public class ClienteService {

    private static final ZoneId ZONA_SP = ZoneId.of("America/Sao_Paulo");
    private static final int IDADE_MAXIMA = 120;
    private static final String FORMATO_EMAIL = "[^@\\s]+@[^@\\s]+";

    @Autowired
    private ClienteRepository repository;
    @Autowired
    private UsuarioRepository usuarioRepository;

    public Cliente buscarPorUsuario(Long usuarioId) {
        return repository.findByUsuarioId(usuarioId)
                .orElseThrow(() -> new NaoEncontradoException("Cliente não encontrado"));
    }

    @Transactional
    public Cliente cadastrar(DadosCadastroCliente dados, Usuario usuario) {
        String cpf = conferirCpf(dados.cpf(), null);
        validarDataNascimento(dados.dataNascimento());

        var cliente = new Cliente(dados, usuario, cpf);
        return repository.save(cliente);
    }

    @Transactional
    public Cliente atualizar(Cliente cliente, DadosAtualizarCliente dados) {
        cliente.atualizarCpf(conferirCpf(dados.cpf(), cliente.getCpf()));

        if (!Objects.equals(dados.dataNascimento(), cliente.getDataNascimento()))
            validarDataNascimento(dados.dataNascimento());

        // ✅ atualiza os outros campos
        cliente.atualizarInformacoes(dados);

        return cliente;
    }

    /** Exclusão definitiva. O banco apaga junto o diário e os lembretes (ON DELETE CASCADE). */
    @Transactional
    public void excluir(Cliente cliente) {
        Usuario usuario = cliente.getUsuario();
        repository.delete(cliente);
        usuarioRepository.delete(usuario);
    }

    /** O e-mail é o login, então vale para clientes e usuários, sem diferenciar maiúsculas. */
    public void conferirEmailLivre(String email) {
        if (repository.existsByEmailIgnoreCase(email) || usuarioRepository.existsByLoginIgnoreCase(email))
            throw new ConflitoException("E-mail já cadastrado");
    }

    @Transactional
    public void atualizarEmail(Cliente cliente, String email) {
        String atual = cliente.getUsuario().getLogin();
        if (!email.equalsIgnoreCase(atual)) {
            if (!email.matches(FORMATO_EMAIL)) throw new ValidacaoException("E-mail inválido");
            conferirEmailLivre(email);
        }
        cliente.getUsuario().setLogin(email);
        cliente.atualizarEmail(email);
    }

    /**
     * Devolve o CPF a gravar. Em branco ou igual ao atual não muda nada:
     * cadastros antigos podem ter um CPF que a regra de hoje recusaria.
     */
    private String conferirCpf(String informado, String atual) {
        if (informado == null || informado.isBlank()) return atual;

        String cpf = CpfUtil.normalizar(informado);
        if (cpf.equals(CpfUtil.normalizar(atual))) return atual;

        if (!CpfValidator.isValidCPF(cpf)) throw new ValidacaoException("CPF inválido");

        // Edições antigas gravaram o CPF sem pontuação
        if (repository.existsByCpfIn(List.of(cpf, cpf.replaceAll("\\D", ""))))
            throw new ConflitoException("CPF já cadastrado");
        return cpf;
    }

    private void validarDataNascimento(LocalDate dataNascimento) {
        if (dataNascimento == null) {
            return;
        }

        LocalDate hoje = LocalDate.now(ZONA_SP);

        if (dataNascimento.isAfter(hoje)) {
            throw new ValidacaoException("Data de nascimento não pode ser futura");
        }

        if (dataNascimento.isBefore(hoje.minusYears(IDADE_MAXIMA))) {
            throw new ValidacaoException("Data de nascimento inválida");
        }
    }
}