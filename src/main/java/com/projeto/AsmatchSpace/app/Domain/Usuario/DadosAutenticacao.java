package com.projeto.AsmatchSpace.app.Domain.Usuario;

import jakarta.validation.constraints.NotBlank;

public record DadosAutenticacao(
        // Sem @Email: um login antigo fora do padrão ainda precisa entrar
        @NotBlank(message = "E-mail é obrigatório") String login,
        @NotBlank(message = "Senha é obrigatória") String senha
) {}
