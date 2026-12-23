package com.projeto.AsmatchSpace.app.Domain.Usuario;

/** Regra única de senha nova, usada no cadastro, na recuperação e na troca. */
public final class RegraDeSenha {

    public static final int MINIMO = 8;
    public static final String MENSAGEM = "Senha deve ter no mínimo " + MINIMO + " caracteres";

    private RegraDeSenha() {
    }
}
