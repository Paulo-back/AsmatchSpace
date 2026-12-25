package com.projeto.AsmatchSpace.app.Controller;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import com.projeto.AsmatchSpace.app.Security.LimitadorDeTentativas;
import com.projeto.AsmatchSpace.app.Security.TokenService;
import com.projeto.AsmatchSpace.app.exception.TratadorDeErros;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AutenticacaoControllerTest {

    private final AuthenticationManager manager = mock(AuthenticationManager.class);
    private final TokenService tokens = mock(TokenService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new AutenticacaoController(manager, tokens, new LimitadorDeTentativas()))
            .setControllerAdvice(new TratadorDeErros())
            .build();

    private final Cliente cliente = mock(Cliente.class);

    AutenticacaoControllerTest() {
        when(cliente.getAtivo()).thenReturn(true);
        Usuario usuario = new Usuario("a@x.com", "hash");
        usuario.setCliente(cliente);

        when(manager.authenticate(any())).thenThrow(new BadCredentialsException("x"));
        doReturn(new UsernamePasswordAuthenticationToken(usuario, null))
                .when(manager).authenticate(argThat(a -> a != null && "certa".equals(a.getCredentials())));
        when(tokens.gerarToken(usuario)).thenReturn("jwt");
    }

    private ResultActions login(String senha) throws Exception {
        return enviar("{\"login\":\"a@x.com\",\"senha\":\"" + senha + "\"}");
    }

    private ResultActions enviar(String json) throws Exception {
        return mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private void recusa(String mensagem, String json) throws Exception {
        enviar(json).andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensagem").value(mensagem));
    }

    @Test
    void semEmailOuSenhaResponde400SemConferirASenha() throws Exception {
        recusa("E-mail é obrigatório", "{\"senha\":\"certa\"}");
        recusa("E-mail é obrigatório", "{\"login\":null,\"senha\":\"certa\"}");
        recusa("E-mail é obrigatório", "{\"login\":\"  \",\"senha\":\"certa\"}");
        recusa("Senha é obrigatória", "{\"login\":\"a@x.com\"}");
        recusa("Senha é obrigatória", "{\"login\":\"a@x.com\",\"senha\":\"  \"}");
        enviar("{}").andExpect(status().isBadRequest());
        verify(manager, never()).authenticate(any());
    }

    @Test
    void pedidoIncompletoNaoGastaTentativa() throws Exception {
        for (int i = 0; i < 15; i++) enviar("{\"login\":\"a@x.com\"}").andExpect(status().isBadRequest());
        login("certa").andExpect(status().isOk());
    }

    @Test
    void responde429DepoisDeDezErrosMesmoComASenhaCerta() throws Exception {
        for (int i = 0; i < 10; i++) login("errada").andExpect(status().isUnauthorized());
        login("certa").andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.mensagem").value(
                        "Muitas tentativas de login. Aguarde até 15 minutos e tente novamente."));
        verify(manager, times(10)).authenticate(any());
    }

    @Test
    void contaDesativadaNaoRecebeToken() throws Exception {
        when(cliente.getAtivo()).thenReturn(false);
        login("certa").andExpect(status().isForbidden());
        verify(tokens, never()).gerarToken(any());
    }

    @Test
    void acertarASenhaZeraAContagem() throws Exception {
        for (int i = 0; i < 9; i++) login("errada");
        login("certa").andExpect(status().isOk());
        for (int i = 0; i < 10; i++) login("errada").andExpect(status().isUnauthorized());
    }
}
