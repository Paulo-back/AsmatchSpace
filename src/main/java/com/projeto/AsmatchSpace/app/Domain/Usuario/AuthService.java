package com.projeto.AsmatchSpace.app.Domain.Usuario;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.ClienteRepository;
import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.DadosAlterarSenha;
import com.projeto.AsmatchSpace.app.Security.EmailService;
import com.projeto.AsmatchSpace.app.Security.LimitadorDeTentativas;
import com.projeto.AsmatchSpace.app.exception.NaoEncontradoException;
import com.projeto.AsmatchSpace.app.exception.ValidacaoException;
import jakarta.transaction.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

@Service
public class AuthService {

    private static final ZoneId ZONA_SP = ZoneId.of("America/Sao_Paulo");
    private static final int VALIDADE_CODIGO_MINUTOS = 15;
    private static final int MAXIMO_TENTATIVAS_CODIGO = 5;

    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final LimitadorDeTentativas limitador;
    private final SecureRandom random = new SecureRandom();

    public AuthService(ClienteRepository clienteRepository,
                       UsuarioRepository usuarioRepository,
                       PasswordEncoder passwordEncoder,
                       EmailService emailService,
                       LimitadorDeTentativas limitador) {
        this.clienteRepository = clienteRepository;
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.limitador = limitador;
    }

    /** Termina igual com ou sem cadastro, para não revelar quais e-mails existem. */
    @Transactional
    public void solicitarCodigoRecuperacao(String email) {
        // Antes da consulta: o limite vale igual para e-mail cadastrado ou não
        limitador.registrarPedidoDeCodigo(email);

        Optional<Cliente> opt = clienteRepository.findByEmail(email);

        if (opt.isPresent()) {
            Usuario usuario = opt.get().getUsuario();
            LocalDateTime agora = LocalDateTime.now(ZONA_SP);

            String codigo = String.format("%06d", random.nextInt(1_000_000));
            usuario.definirCodigoRecuperacao(codigo, agora.plusMinutes(VALIDADE_CODIGO_MINUTOS));

            emailService.enviarCodigoRecuperacao(email, codigo);
        }
    }

    /**
     * Devolve false se o código não vale. Não lança exceção de propósito:
     * ela desfaria a transação e, com isso, a contagem de erros que cancela o código.
     */
    @Transactional
    public boolean redefinirSenhaComCodigo(RedefinirSenhaComCodigoRequest req) {
        Optional<Usuario> opt = usuarioRepository.buscarPorEmailDoClienteComTrava(req.email());

        if (opt.isEmpty() || !opt.get().codigoValido(req.codigo())) {
            // Mesma resposta em todos os casos; no 5º erro o código deixa de valer
            opt.ifPresent(u -> u.registrarErroDeCodigo(MAXIMO_TENTATIVAS_CODIGO));
            return false;
        }

        Usuario usuario = opt.get();
        usuario.setSenha(passwordEncoder.encode(req.novaSenha()));
        usuario.registrarTrocaDeSenha();
        usuario.limparCodigoRecuperacao(); // uso único

        return true;
    }

    @Transactional
    public void alterarSenha(Long usuarioId, DadosAlterarSenha dados) {
        // Busca de novo: o usuário logado foi lido fora desta transação, e mudar aquele objeto não gravaria nada
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new NaoEncontradoException("Usuário não encontrado"));

        if (!passwordEncoder.matches(dados.senhaAtual(), usuario.getSenha()))
            throw new ValidacaoException("Senha atual incorreta");
        if (!dados.novaSenha().equals(dados.confirmarSenha()))
            throw new ValidacaoException("As senhas não coincidem");

        usuario.setSenha(passwordEncoder.encode(dados.novaSenha()));
        usuario.registrarTrocaDeSenha();
    }
}