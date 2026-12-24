package com.projeto.AsmatchSpace.app.Domain.CadastroUsuario;

import com.projeto.AsmatchSpace.app.Domain.CpfUtil;
import com.projeto.AsmatchSpace.app.Domain.CpfValidator;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Role;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import com.projeto.AsmatchSpace.app.Domain.Usuario.UsuarioRepository;
import com.projeto.AsmatchSpace.app.exception.ConflitoException;
import com.projeto.AsmatchSpace.app.exception.NaoEncontradoException;
import com.projeto.AsmatchSpace.app.exception.ValidacaoException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ClienteService {

    private static final ZoneId ZONA_SP = ZoneId.of("America/Sao_Paulo");
    private static final int IDADE_MAXIMA = 120;
    private static final String FORMATO_EMAIL = "[^@\\s]+@[^@\\s]+";

    private final ClienteRepository repository;
    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    public Cliente buscarPorUsuario(Long usuarioId) {
        return repository.findByUsuarioId(usuarioId)
                .orElseThrow(() -> new NaoEncontradoException("Cliente não encontrado"));
    }

    public Page<Cliente> listar(Pageable paginacao) {
        return repository.findAll(paginacao);
    }

    @Transactional
    public Cliente cadastrar(DadosCadastroCliente dados) {
        conferirEmailLivre(dados.email());
        String cpf = conferirCpf(dados.cpf(), null);
        validarDataNascimento(dados.dataNascimento());

        var usuario = new Usuario(dados.email(), passwordEncoder.encode(dados.senha()));
        usuarioRepository.save(usuario);
        return repository.save(new Cliente(dados, usuario, cpf));
    }

    @Transactional
    public Cliente atualizarPerfil(Long usuarioId, DadosAtualizarCliente dados) {
        var cliente = buscarPorUsuario(usuarioId);
        atualizar(cliente, dados);
        return cliente;
    }

    /** Usa as mesmas regras do próprio usuário. Se algum dado for recusado, nada é gravado. */
    @Transactional
    public Cliente atualizarComoAdmin(Long id, DadosAtualizarClienteAdmin dados, Long usuarioIdDoAdmin) {
        var cliente = buscarPorId(id);
        boolean propriaConta = cliente.getUsuario().getId().equals(usuarioIdDoAdmin);

        atualizar(cliente, new DadosAtualizarCliente(
                dados.nome(),
                dados.medicamentos(),
                dados.telefone(),
                dados.sexo(),
                dados.dataNascimento(),
                dados.problema_respiratorio(),
                dados.cpf(),
                dados.alergias(),
                dados.contatoEmergencia(),
                dados.endereco()
        ));

        if (dados.email() != null && !dados.email().isBlank())
            atualizarEmail(cliente, dados.email());

        if (dados.role() != null && !dados.role().isBlank()) {
            Role papel = converterPapel(dados.role());
            if (propriaConta && papel != Role.ROLE_ADMIN)
                throw new ValidacaoException("Peça a outro administrador para mudar o seu acesso.");
            cliente.getUsuario().setRole(papel);
        }

        if (dados.ativo() != null) {
            if (dados.ativo()) cliente.reativar();
            else desativar(cliente, usuarioIdDoAdmin);
        }
        return cliente;
    }

    /** Só bloqueia o acesso; os dados continuam no banco. */
    @Transactional
    public void desativar(Long id, Long usuarioIdDoAdmin) {
        desativar(buscarPorId(id), usuarioIdDoAdmin);
    }

    private static void desativar(Cliente cliente, Long usuarioIdDoAdmin) {
        // O admin ficaria sem acesso e não teria como reativar a conta
        if (cliente.getUsuario().getId().equals(usuarioIdDoAdmin))
            throw new ValidacaoException("Peça a outro administrador para desativar a sua conta.");
        cliente.inativar();
    }

    @Transactional
    public void excluirPropriaConta(Long usuarioId) {
        excluir(buscarPorUsuario(usuarioId));
    }

    @Transactional
    public void excluirComoAdmin(Long id, Long usuarioIdDoAdmin) {
        var cliente = buscarPorId(id);
        // Impede o admin de excluir a própria conta por engano
        if (cliente.getUsuario().getId().equals(usuarioIdDoAdmin))
            throw new ValidacaoException("Não é possível excluir a própria conta");
        excluir(cliente);
    }

    private Cliente buscarPorId(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("Cliente não encontrado"));
    }

    private void atualizar(Cliente cliente, DadosAtualizarCliente dados) {
        cliente.atualizarCpf(conferirCpf(dados.cpf(), cliente.getCpf()));

        if (!Objects.equals(dados.dataNascimento(), cliente.getDataNascimento()))
            validarDataNascimento(dados.dataNascimento());

        // ✅ atualiza os outros campos
        cliente.atualizarInformacoes(dados);
    }

    /** Exclusão definitiva. O banco apaga junto o diário e os lembretes (ON DELETE CASCADE). */
    private void excluir(Cliente cliente) {
        Usuario usuario = cliente.getUsuario();
        repository.delete(cliente);
        usuarioRepository.delete(usuario);
    }

    private static Role converterPapel(String papel) {
        try {
            return Role.valueOf(papel.startsWith("ROLE_") ? papel : "ROLE_" + papel);
        } catch (IllegalArgumentException e) {
            throw new ValidacaoException("Perfil de acesso inválido");
        }
    }

    /** O e-mail é o login, então vale para clientes e usuários, sem diferenciar maiúsculas. */
    private void conferirEmailLivre(String email) {
        if (repository.existsByEmailIgnoreCase(email) || usuarioRepository.existsByLoginIgnoreCase(email))
            throw new ConflitoException("E-mail já cadastrado");
    }

    private void atualizarEmail(Cliente cliente, String email) {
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