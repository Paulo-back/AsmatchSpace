package com.projeto.AsmatchSpace.app.Security;

import com.projeto.AsmatchSpace.app.exception.MuitasTentativasException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Locale;

/**
 * Limites de login e de pedido de código, por e-mail.
 * A contagem fica na memória: zera ao reiniciar e vale para uma única instância do servidor.
 * O e-mail é contado exista ou não uma conta, para a resposta não revelar quem é cadastrado.
 */
@Component
public class LimitadorDeTentativas {

    private static final int MAXIMO_DE_CHAVES = 50_000;
    private static final int TAMANHO_MAXIMO_CHAVE = 254;

    private final JanelaDeTentativas logins;
    private final JanelaDeTentativas codigosPorMinuto;
    private final JanelaDeTentativas codigosPorHora;

    @Autowired
    public LimitadorDeTentativas() {
        this(Clock.systemUTC());
    }

    LimitadorDeTentativas(Clock clock) {
        this.logins = new JanelaDeTentativas(10, Duration.ofMinutes(15), MAXIMO_DE_CHAVES, clock);
        this.codigosPorMinuto = new JanelaDeTentativas(1, Duration.ofMinutes(1), MAXIMO_DE_CHAVES, clock);
        this.codigosPorHora = new JanelaDeTentativas(5, Duration.ofHours(1), MAXIMO_DE_CHAVES, clock);
    }

    /** Chamar antes de conferir a senha: assim tentativas simultâneas também são contadas. */
    public void registrarTentativaDeLogin(String login) {
        if (!logins.tentar(chave(login))) {
            throw new MuitasTentativasException(
                    "Muitas tentativas de login. Aguarde até 15 minutos e tente novamente.");
        }
    }

    public void registrarLoginComSucesso(String login) {
        logins.limpar(chave(login));
    }

    public void registrarPedidoDeCodigo(String email) {
        String chave = chave(email);
        if (!codigosPorMinuto.tentar(chave)) {
            throw new MuitasTentativasException(
                    "Aguarde um minuto antes de solicitar um novo código.");
        }
        if (!codigosPorHora.tentar(chave)) {
            throw new MuitasTentativasException(
                    "Muitos códigos solicitados. Aguarde até uma hora e tente novamente.");
        }
    }

    private static String chave(String email) {
        String normalizado = email.trim().toLowerCase(Locale.ROOT);
        return normalizado.length() <= TAMANHO_MAXIMO_CHAVE
                ? normalizado
                : normalizado.substring(0, TAMANHO_MAXIMO_CHAVE);
    }
}
