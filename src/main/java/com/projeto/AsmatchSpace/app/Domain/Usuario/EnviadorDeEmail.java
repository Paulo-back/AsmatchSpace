package com.projeto.AsmatchSpace.app.Domain.Usuario;

public interface EnviadorDeEmail {

    /** Não espera o envio terminar, e uma falha nele não chega a quem chamou. */
    void enviarCodigoRecuperacao(String destinatario, String codigo);
}
