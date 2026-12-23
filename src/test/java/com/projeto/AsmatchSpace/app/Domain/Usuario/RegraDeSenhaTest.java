package com.projeto.AsmatchSpace.app.Domain.Usuario;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.DadosAlterarSenha;
import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.DadosCadastroCliente;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RegraDeSenhaTest {

    private final Validator validador = Validation.buildDefaultValidatorFactory().getValidator();

    private List<String> erros(Object dados) {
        return validador.validate(dados).stream().map(ConstraintViolation::getMessage).sorted().toList();
    }

    private Object cadastro(String senha) {
        return new DadosCadastroCliente("Ana", "a@x.com", null, null, senha, "F",
                LocalDate.of(1990, 1, 1), null, null, null, null);
    }

    private Object recuperacao(String senha) {
        return new RedefinirSenhaComCodigoRequest("a@x.com", "123456", senha);
    }

    private Object troca(String senha) {
        return new DadosAlterarSenha("antiga", senha, senha);
    }

    @Test
    void seteCaracteresSaoRecusadosComAMesmaMensagemNosTresFluxos() {
        var esperado = List.of("Senha deve ter no mínimo 8 caracteres");
        assertEquals(esperado, erros(cadastro("1234567")));
        assertEquals(esperado, erros(recuperacao("1234567")));
        assertEquals(esperado, erros(troca("1234567")));
    }

    @Test
    void oitoCaracteresSaoAceitosNosTresFluxos() {
        assertEquals(List.of(), erros(cadastro("12345678")));
        assertEquals(List.of(), erros(recuperacao("12345678")));
        assertEquals(List.of(), erros(troca("12345678")));
    }

    @Test
    void trocaExigeTodosOsCampos() {
        assertEquals(List.of("Confirmação da senha é obrigatória", "Senha atual é obrigatória",
                "Senha é obrigatória"), erros(new DadosAlterarSenha(null, null, null)));
    }
}
