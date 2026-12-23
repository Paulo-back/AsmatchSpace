package com.projeto.AsmatchSpace.app.Domain.Usuario;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.ClienteRepository;
import com.projeto.AsmatchSpace.app.Security.EmailService;
import com.projeto.AsmatchSpace.app.Security.LimitadorDeTentativas;
import jakarta.transaction.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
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

    @Transactional
    public ResponseEntity<?> solicitarCodigoRecuperacao(String email) {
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

        // Resposta idêntica com ou sem cadastro — evita enumeração de emails
        return ResponseEntity.ok(Map.of("mensagem",
                "Se o email estiver cadastrado, um código foi enviado."));
    }

    @Transactional
    public ResponseEntity<?> redefinirSenhaComCodigo(RedefinirSenhaComCodigoRequest req) {
        Optional<Usuario> opt = usuarioRepository.buscarPorEmailDoClienteComTrava(req.email());

        if (opt.isEmpty() || !opt.get().codigoValido(req.codigo())) {
            // Mesma resposta em todos os casos; no 5º erro o código deixa de valer
            opt.ifPresent(u -> u.registrarErroDeCodigo(MAXIMO_TENTATIVAS_CODIGO));
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("mensagem", "Código inválido ou expirado."));
        }

        Usuario usuario = opt.get();
        usuario.setSenha(passwordEncoder.encode(req.novaSenha()));
        usuario.registrarTrocaDeSenha();
        usuario.limparCodigoRecuperacao(); // uso único

        return ResponseEntity.ok(Map.of("mensagem", "Senha redefinida com sucesso."));
    }
}