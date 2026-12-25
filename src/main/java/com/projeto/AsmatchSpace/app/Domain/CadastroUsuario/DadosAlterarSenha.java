package com.projeto.AsmatchSpace.app.Domain.CadastroUsuario;

import com.projeto.AsmatchSpace.app.Domain.Usuario.RegraDeSenha;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DadosAlterarSenha(
        @NotBlank(message = "Senha atual é obrigatória")
        String senhaAtual,

        @NotBlank(message = "Senha é obrigatória")
        @Size(min = RegraDeSenha.MINIMO, message = RegraDeSenha.MENSAGEM)
        String novaSenha,

        @NotBlank(message = "Confirmação da senha é obrigatória")
        String confirmarSenha
) {}
