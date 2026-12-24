package com.projeto.AsmatchSpace.app.Security;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import com.projeto.AsmatchSpace.app.Domain.Usuario.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SecurityFilterTest {

    private final TokenService tokens = mock(TokenService.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final SecurityFilter filtro = new SecurityFilter();
    private final Cliente cliente = mock(Cliente.class);
    private final Usuario usuario = new Usuario("a@x.com", "hash");

    SecurityFilterTest() {
        ReflectionTestUtils.setField(filtro, "tokenService", tokens);
        ReflectionTestUtils.setField(filtro, "repository", usuarios);
        usuario.setId(1L);
        usuario.setCliente(cliente);
        when(tokens.getUserId("jwt")).thenReturn(1L);
        when(tokens.getSubject("jwt")).thenReturn("a@x.com");
        when(usuarios.findByLogin("a@x.com")).thenReturn(Optional.of(usuario));
    }

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    private Authentication autenticacaoDepoisDoFiltro() throws Exception {
        SecurityContextHolder.clearContext();
        var requisicao = new MockHttpServletRequest();
        requisicao.addHeader("Authorization", "Bearer jwt");
        var cadeia = new MockFilterChain();
        filtro.doFilter(requisicao, new MockHttpServletResponse(), cadeia);
        assertNotNull(cadeia.getRequest(), "a requisição deve seguir para o Spring Security decidir");
        return SecurityContextHolder.getContext().getAuthentication();
    }

    @Test
    void contaAtivaEAutenticada() throws Exception {
        when(cliente.getAtivo()).thenReturn(true);
        assertSame(usuario, autenticacaoDepoisDoFiltro().getPrincipal());
    }

    @Test
    void tokenDeixaDeValerQuandoAContaEDesativada() throws Exception {
        when(cliente.getAtivo()).thenReturn(true, false);
        assertNotNull(autenticacaoDepoisDoFiltro());
        assertNull(autenticacaoDepoisDoFiltro());
    }

    @Test
    void contaSemSituacaoDefinidaNaoEntra() throws Exception {
        when(cliente.getAtivo()).thenReturn(null);
        assertNull(autenticacaoDepoisDoFiltro());
    }

    @Test
    void tokenAnteriorATrocaDeSenhaContinuaRecusado() throws Exception {
        when(cliente.getAtivo()).thenReturn(true);
        when(tokens.getIssuedAt("jwt")).thenReturn(Instant.now().minusSeconds(60));
        usuario.registrarTrocaDeSenha();
        assertNull(autenticacaoDepoisDoFiltro());
    }

    @Test
    void tokenNaoValeSeOEmailPassouParaOutraConta() throws Exception {
        when(cliente.getAtivo()).thenReturn(true);
        when(tokens.getUserId("jwt")).thenReturn(2L, (Long) null);
        assertNull(autenticacaoDepoisDoFiltro());
        assertNull(autenticacaoDepoisDoFiltro());
    }

    @Test
    void tokenInvalidoOuContaInexistenteNaoEntra() throws Exception {
        when(usuarios.findByLogin("a@x.com")).thenReturn(Optional.empty());
        assertNull(autenticacaoDepoisDoFiltro());
        when(tokens.getSubject("jwt")).thenThrow(new RuntimeException("expirado"));
        assertNull(autenticacaoDepoisDoFiltro());
    }

    @Test
    void falhaDoBancoNaoPareceTokenInvalido() {
        when(usuarios.findByLogin("a@x.com")).thenThrow(new DataAccessResourceFailureException("banco fora"));
        assertThrows(DataAccessResourceFailureException.class, this::autenticacaoDepoisDoFiltro);
    }
}
