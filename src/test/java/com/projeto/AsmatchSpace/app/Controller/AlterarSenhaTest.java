package com.projeto.AsmatchSpace.app.Controller;

import com.projeto.AsmatchSpace.app.Domain.Usuario.AuthService;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import com.projeto.AsmatchSpace.app.Domain.Usuario.UsuarioRepository;
import com.projeto.AsmatchSpace.app.exception.TratadorDeErros;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AlterarSenhaTest {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final Usuario usuario = new Usuario("a@x.com", encoder.encode("curta1"));
    private final MockMvc mvc;

    AlterarSenhaTest() {
        var usuarios = mock(UsuarioRepository.class);
        when(usuarios.findById(1L)).thenReturn(Optional.of(usuario));

        var controller = new ClienteController();
        ReflectionTestUtils.setField(controller, "authService",
                new AuthService(null, usuarios, encoder, null, null));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new TratadorDeErros())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    }

    @BeforeEach
    void entrar() {
        // Objeto separado, como na segurança: a senha tem de mudar no usuário do banco, não neste
        var logado = new Usuario("a@x.com", "hash");
        logado.setId(1L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(logado, null, logado.getAuthorities()));
    }

    @AfterEach
    void sair() {
        SecurityContextHolder.clearContext();
    }

    private ResultActions trocar(String atual, String nova, String confirmar) throws Exception {
        return mvc.perform(put("/clientes/senha")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"senhaAtual\":\"" + atual + "\",\"novaSenha\":\"" + nova
                        + "\",\"confirmarSenha\":\"" + confirmar + "\"}"));
    }

    private void recusa(String mensagem, ResultActions resposta) throws Exception {
        resposta.andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensagem").value(mensagem));
        assertTrue(encoder.matches("curta1", usuario.getSenha()), "a senha não pode mudar");
        assertNull(usuario.getSenhaAlteradaEm());
    }

    @Test
    void recusasExplicamOMotivoENaoMudamASenha() throws Exception {
        recusa("Senha atual incorreta", trocar("errada", "nova-senha", "nova-senha"));
        recusa("As senhas não coincidem", trocar("curta1", "nova-senha", "outra-senha"));
        recusa("Senha deve ter no mínimo 8 caracteres", trocar("curta1", "1234567", "1234567"));
    }

    @Test
    void quemTemSenhaAntigaCurtaConsegueTrocar() throws Exception {
        trocar("curta1", "nova-senha", "nova-senha").andExpect(status().isNoContent());
        assertTrue(encoder.matches("nova-senha", usuario.getSenha()));
        assertNotNull(usuario.getSenhaAlteradaEm());
    }
}
