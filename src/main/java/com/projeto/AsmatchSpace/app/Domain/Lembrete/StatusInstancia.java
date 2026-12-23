package com.projeto.AsmatchSpace.app.Domain.Lembrete;

public enum StatusInstancia {
    PENDENTE,
    CONCLUIDO,
    IGNORADO,
    /** Dia removido pela pessoa: a linha fica para que ele nao seja gerado de novo. */
    EXCLUIDO
}
