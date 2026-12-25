package com.projeto.AsmatchSpace.app.Integracao;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.projeto.AsmatchSpace.app.Domain.Usuario.EnviadorDeEmail;
import com.zaxxer.hikari.HikariDataSource;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Servidor completo (segurança, controllers, services e migrations) em um PostgreSQL temporário.
 * Os pedidos são HTTP de verdade, então o teste vê a mesma resposta que o app.
 * O banco instalado na máquina não é usado, e nenhum e-mail é enviado.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "api.security.token.secret=segredo-usado-somente-nos-testes",
        "spring.jpa.hibernate.ddl-auto=none", // como em produção: só as migrations criam o banco
        "spring.jpa.show-sql=false"
})
@Import(ServidorDeTeste.BancoTemporario.class)
public abstract class ServidorDeTeste {

    protected static final String SENHA = "Senha@123";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();
    /** E-mails sempre novos: o limite de tentativas fica na memória do servidor entre os testes. */
    private static final AtomicInteger CONTADOR = new AtomicInteger();

    @LocalServerPort
    private int porta;
    @Autowired
    protected JdbcTemplate banco;
    @MockitoBean
    protected EnviadorDeEmail emails;

    @TestConfiguration(proxyBeanMethods = false)
    static class BancoTemporario {
        @Bean(destroyMethod = "close")
        EmbeddedPostgres postgres() throws IOException {
            // Banco descartável: não precisa esperar a gravação em disco
            return EmbeddedPostgres.builder().setServerConfig("fsync", "off").start();
        }

        /** Com pool e o mesmo limite de conexões da produção. */
        @Bean
        HikariDataSource dataSource(EmbeddedPostgres postgres) {
            var pool = new HikariDataSource();
            pool.setDataSource(postgres.getPostgresDatabase());
            pool.setMaximumPoolSize(3);
            return pool;
        }

        /** Mesma criptografia, com menos repetições: o custo normal só deixaria os testes lentos. */
        @Bean
        @Primary
        BCryptPasswordEncoder encoderRapido() {
            return new BCryptPasswordEncoder(4);
        }
    }

    /** O id do usuário é diferente do id do cliente, para o teste acusar uma troca entre os dois. */
    protected record Conta(Long clienteId, Long usuarioId, String email, String token) {
    }

    protected record Resposta(int status, String texto, HttpResponse<byte[]> original) {
        JsonNode json() {
            try {
                return JSON.readTree(texto);
            } catch (IOException e) {
                throw new AssertionError("Resposta não é JSON: " + texto, e);
            }
        }

        String mensagem() {
            return json().path("mensagem").asText();
        }

        Resposta espera(int esperado) {
            assertEquals(esperado, status, () -> original.request().method() + " "
                    + original.request().uri().getPath() + " respondeu: " + texto);
            return this;
        }
    }

    @BeforeEach
    void limparBanco() {
        banco.execute("TRUNCATE usuarios, clientes, lembrete_templates, lembrete_instancias, diario_sintomas"
                + " RESTART IDENTITY CASCADE");
        banco.execute("SELECT setval(pg_get_serial_sequence('usuarios', 'id'), 1000)");
    }

    protected static LocalDate hoje() {
        return LocalDate.now(ZoneId.of("America/Sao_Paulo"));
    }

    protected Resposta pedir(String metodo, String caminho, String autorizacao, String corpo) {
        var pedido = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .method(metodo, corpo == null
                        ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corpo));
        if (corpo != null) pedido.header("Content-Type", "application/json");
        if (autorizacao != null) pedido.header("Authorization", autorizacao);
        try {
            var resposta = HTTP.send(pedido.build(), HttpResponse.BodyHandlers.ofByteArray());
            return new Resposta(resposta.statusCode(),
                    new String(resposta.body(), StandardCharsets.UTF_8), resposta);
        } catch (IOException e) {
            throw new AssertionError(metodo + " " + caminho + " não teve resposta", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    protected Resposta pedir(String metodo, String caminho, Conta conta, String corpo) {
        return pedir(metodo, caminho, "Bearer " + conta.token(), corpo);
    }

    protected Resposta pedir(String metodo, String caminho, Conta conta) {
        return pedir(metodo, caminho, conta, null);
    }

    protected Resposta entrar(String email, String senha) {
        return pedir("POST", "/login", (String) null,
                "{\"login\":\"%s\",\"senha\":\"%s\"}".formatted(email, senha));
    }

    protected static String novoEmail(String nome) {
        return nome + CONTADOR.incrementAndGet() + "@example.com";
    }

    protected static String cadastro(String nome, String email, String cpf) {
        return """
                {"nome":"%s","email":"%s","cpf":"%s","senha":"%s","sexo":"F","dataNascimento":"1990-05-10"}
                """.formatted(nome, email, cpf, SENHA);
    }

    protected Conta novaConta(String nome) {
        String email = novoEmail(nome);
        pedir("POST", "/clientes/cadastro", (String) null, cadastro(nome, email, "")).espera(201);
        return contaDe(email);
    }

    protected Conta novoAdmin() {
        String email = novoEmail("admin");
        pedir("POST", "/clientes/cadastro", (String) null, cadastro("admin", email, "")).espera(201);
        banco.update("UPDATE usuarios SET role = 'ROLE_ADMIN' WHERE login = ?", email);
        return contaDe(email);
    }

    private Conta contaDe(String email) {
        String token = entrar(email, SENHA).espera(200).json().path("token").asText();
        return banco.queryForObject(
                "SELECT c.id, u.id FROM clientes c JOIN usuarios u ON u.id = c.usuario_id WHERE u.login = ?",
                (linha, n) -> new Conta(linha.getLong(1), linha.getLong(2), email, token), email);
    }

    protected Long novoDiario(Conta conta, LocalDate data, String titulo) {
        return pedir("POST", "/diario/cadastro", conta, """
                {"data":"%s","horario":"08:30:00","titulo":"%s","intensidade":"Leve","descricao":"Tosse"}
                """.formatted(data, titulo)).espera(200).json().path("id").asLong();
    }

    /** Os campos opcionais vão prontos em "extras", por exemplo: ,"tipoRecorrencia":"DIARIA" */
    protected Long novoLembrete(Conta conta, LocalDate inicio, String extras) {
        return pedir("POST", "/lembretes/templates", conta, """
                {"titulo":"Bombinha","horario":"08:00:00","dataInicio":"%s"%s}
                """.formatted(inicio, extras)).espera(200).json().path("id").asLong();
    }

    protected int contar(String tabela) {
        return banco.queryForObject("SELECT count(*) FROM " + tabela, Integer.class);
    }

    /** Conteúdo das tabelas, para conferir que um pedido recusado não mudou nada. */
    protected List<String> fotoDoBanco() {
        return List.of("usuarios", "clientes", "lembrete_templates", "lembrete_instancias", "diario_sintomas")
                .stream()
                .map(t -> t + banco.queryForList("SELECT t::text FROM " + t + " t ORDER BY id", String.class))
                .toList();
    }
}
