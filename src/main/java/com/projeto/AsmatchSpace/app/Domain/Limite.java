package com.projeto.AsmatchSpace.app.Domain;

import com.projeto.AsmatchSpace.app.exception.ValidacaoException;

/** Limites dos números que vêm na URL; fora deles a resposta é 400. */
public final class Limite {

    private Limite() {
    }

    public static void conferir(String nome, int valor, int minimo, int maximo) {
        if (valor < minimo || valor > maximo)
            throw new ValidacaoException(nome + " deve estar entre " + minimo + " e " + maximo);
    }
}
