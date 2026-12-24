package com.projeto.AsmatchSpace.app.Security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** Nenhum e-mail sai daqui: as chamadas param em um servidor falso. */
class BrevoEmailServiceTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer brevo = MockRestServiceServer.bindTo(builder).build();
    private final BrevoEmailService emails = new BrevoEmailService(builder, "chave-de-teste");

    @Test
    void enviaOCodigoParaODestinatario() {
        brevo.expect(requestTo("https://api.brevo.com/v3/smtp/email"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-key", "chave-de-teste"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.to[0].email").value("ana@example.com"))
                .andExpect(jsonPath("$.sender.name").value("Asthma Space"))
                .andExpect(jsonPath("$.textContent").value(containsString("123456")))
                .andRespond(withSuccess());

        emails.enviarCodigoRecuperacao("ana@example.com", "123456");
        brevo.verify();
    }

    @Test
    void falhaNoEnvioNaoChegaAQuemChamou() {
        brevo.expect(anything()).andRespond(withServerError());
        brevo.expect(anything()).andRespond(withException(new IOException("sem rede")));

        assertDoesNotThrow(() -> emails.enviarCodigoRecuperacao("ana@example.com", "123456"));
        assertDoesNotThrow(() -> emails.enviarCodigoRecuperacao("ana@example.com", "123456"));
        brevo.verify();
    }
}
