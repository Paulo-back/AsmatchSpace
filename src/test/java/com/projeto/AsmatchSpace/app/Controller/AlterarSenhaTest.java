package com.projeto.AsmatchSpace.app.Controller;

import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import com.projeto.AsmatchSpace.app.Domain.Usuario.UsuarioRepository;
import com.projeto.AsmatchSpace.app.Security.TokenService;
import com.projeto.AsmatchSpace.app.exception.TratadorDeErros;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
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
        var tokens = mock(TokenService.class);
        var usuarios = mock(UsuarioRepository.class);
        when(tokens.getUserId("jwt")).thenReturn(1L);
        when(usuarios.findById(1L)).thenReturn(Optional.of(usuario));

        var controller = new ClienteController();
        controller.usuarioRepository = usuarios;
        ReflectionTestUtils.setField(controller, "tokenService", tokens);
        ReflectionTestUtils.setField(controller, "passwordEncoder", encoder);
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new TratadorDeErros()).build();
    }

    private ResultActions trocar(String atual, String nova, String confirmar) throws Exception {
        return mvc.perform(put("/clientes/senha").header("Authorization", "Bearer jwt")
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
