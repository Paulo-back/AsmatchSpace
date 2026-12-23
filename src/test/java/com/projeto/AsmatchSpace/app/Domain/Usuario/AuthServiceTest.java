package com.projeto.AsmatchSpace.app.Domain.Usuario;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.ClienteRepository;
import com.projeto.AsmatchSpace.app.Security.EmailService;
import com.projeto.AsmatchSpace.app.Security.LimitadorDeTentativas;
import com.projeto.AsmatchSpace.app.exception.MuitasTentativasException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthServiceTest {

    private static final String EMAIL = "a@x.com";

    private final ClienteRepository clientes = mock(ClienteRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final EmailService email = mock(EmailService.class);
    private final AuthService service =
            new AuthService(clientes, usuarios, encoder, email, new LimitadorDeTentativas());

    private final Usuario usuario = new Usuario(EMAIL, "senha-antiga");

    @BeforeEach
    void preparar() {
        Cliente cliente = mock(Cliente.class);
        when(cliente.getUsuario()).thenReturn(usuario);
        when(clientes.findByEmail(EMAIL)).thenReturn(Optional.of(cliente));
        when(usuarios.buscarPorEmailDoClienteComTrava(EMAIL)).thenReturn(Optional.of(usuario));
        when(encoder.encode("senha-nova")).thenReturn("hash-novo");
        usuario.definirCodigoRecuperacao("123456",
                LocalDateTime.now(ZoneId.of("America/Sao_Paulo")).plusMinutes(15));
    }

    private int redefinir(String codigo) {
        return service.redefinirSenhaComCodigo(
                new RedefinirSenhaComCodigoRequest(EMAIL, codigo, "senha-nova")).getStatusCode().value();
    }

    @Test
    void aceitaOCodigoCertoDepoisDeQuatroErros() {
        for (int i = 0; i < 4; i++) assertEquals(401, redefinir("000000"));
        assertEquals(200, redefinir("123456"));
        assertEquals("hash-novo", usuario.getSenha());
        assertEquals(401, redefinir("123456"), "o código é de uso único");
    }

    @Test
    void cancelaOCodigoNoQuintoErro() {
        for (int i = 0; i < 5; i++) assertEquals(401, redefinir("000000"));
        assertEquals(401, redefinir("123456"));
        assertEquals("senha-antiga", usuario.getSenha());
    }

    @Test
    void novoCodigoZeraOsErros() {
        for (int i = 0; i < 4; i++) redefinir("000000");
        service.solicitarCodigoRecuperacao(EMAIL);
        redefinir("abc");
        assertNotNull(usuario.getCodigoRecuperacao());
        assertEquals(1, usuario.getCodigoTentativas());
    }

    @Test
    void cancelarOCodigoNaoLiberaReenvioAntesDeUmMinuto() {
        service.solicitarCodigoRecuperacao(EMAIL);
        for (int i = 0; i < 5; i++) redefinir("abc");
        assertThrows(MuitasTentativasException.class, () -> service.solicitarCodigoRecuperacao(EMAIL));
        verify(email, times(1)).enviarCodigoRecuperacao(eq(EMAIL), anyString());
    }

    @Test
    void respondeIgualParaEmailCadastradoENaoCadastrado() {
        var cadastrado = service.solicitarCodigoRecuperacao(EMAIL);
        var desconhecido = service.solicitarCodigoRecuperacao("ninguem@x.com");
        assertEquals(cadastrado, desconhecido);

        var erro1 = assertThrows(MuitasTentativasException.class,
                () -> service.solicitarCodigoRecuperacao(EMAIL));
        var erro2 = assertThrows(MuitasTentativasException.class,
                () -> service.solicitarCodigoRecuperacao("ninguem@x.com"));
        assertEquals(erro1.getMessage(), erro2.getMessage());
    }
}
