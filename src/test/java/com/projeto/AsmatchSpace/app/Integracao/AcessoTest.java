package com.projeto.AsmatchSpace.app.Integracao;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Quem pode chamar cada endpoint. Os registros {cliente}, {diario}, {lembrete} e {dia} são sempre da Ana.
 * Um endpoint novo faz o teste falhar até entrar nesta tabela ou na lista de públicos.
 */
class AcessoTest extends ServidorDeTeste {

    private static final Set<String> PUBLICOS = Set.of(
            "GET /", "POST /login", "POST /clientes/cadastro",
            "POST /auth/recuperar-senha/solicitar", "POST /auth/recuperar-senha/redefinir");

    private static final String LEMBRETE = """
            {"titulo":"Novo","horario":"09:00:00","dataInicio":"2026-01-01","tipoRecorrencia":"DIARIA"}""";
    private static final String DIARIO = """
            {"data":"2026-01-01","horario":"09:00:00","titulo":"Novo","intensidade":"Forte","descricao":"Chiado"}""";
    private static final String TROCA_DE_SENHA = """
            {"senhaAtual":"Senha@123","novaSenha":"Outra@123","confirmarSenha":"Outra@123"}""";

    /** Status para a dona dos registros, para outro usuário comum e para o admin. */
    private record Regra(String metodo, String caminho, String corpo, int dona, int outro, int admin) {
        @Override
        public String toString() {
            return metodo + " " + caminho;
        }
    }

    private static Stream<Regra> regras() {
        return Stream.of(
                // Agem sobre a conta de quem pede
                new Regra("GET", "/clientes/me", null, 200, 200, 200),
                new Regra("GET", "/clientes/me/id", null, 200, 200, 200),
                new Regra("PUT", "/clientes/atualizar", "{\"nome\":\"Novo\"}", 200, 200, 200),
                new Regra("PUT", "/clientes/senha", TROCA_DE_SENHA, 204, 204, 204),
                new Regra("POST", "/diario/cadastro", DIARIO, 200, 200, 200),
                new Regra("GET", "/diario/listar", null, 200, 200, 200),
                new Regra("GET", "/relatorios/diario/1", null, 200, 204, 204),
                new Regra("POST", "/lembretes/templates", LEMBRETE, 200, 200, 200),
                new Regra("GET", "/lembretes/templates", null, 200, 200, 200),
                new Regra("GET", "/lembretes/instancias", null, 200, 200, 200),
                new Regra("GET", "/lembretes/instancias/hoje", null, 200, 200, 200),
                // Só a dona: nem o admin mexe no diário e nos lembretes de outra pessoa
                new Regra("PUT", "/diario/atualizar/{diario}", DIARIO, 200, 403, 403),
                new Regra("DELETE", "/diario/delete/{diario}", null, 204, 403, 403),
                new Regra("PUT", "/lembretes/templates/{lembrete}", LEMBRETE, 200, 403, 403),
                new Regra("DELETE", "/lembretes/templates/{lembrete}", null, 204, 403, 403),
                new Regra("PATCH", "/lembretes/instancias/{dia}/status?status=CONCLUIDO", null, 204, 403, 403),
                new Regra("DELETE", "/lembretes/instancias/{dia}", null, 204, 403, 403),
                new Regra("DELETE", "/lembretes/instancias/{dia}/futuras", null, 204, 403, 403),
                // Só o admin
                new Regra("GET", "/clientes/listagem", null, 403, 403, 200),
                new Regra("PUT", "/clientes/atualizar/{cliente}", "{\"nome\":\"Novo\"}", 403, 403, 200),
                new Regra("DELETE", "/clientes/excluir/{cliente}", null, 403, 403, 204),
                // Usuário comum exclui a própria conta, seja qual for o id; admin desativa a conta do id
                new Regra("DELETE", "/clientes/inativar/{cliente}", null, 204, 204, 204));
    }

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping enderecos;

    private Conta ana;
    private Long diario;
    private Long lembrete;
    private Long dia;

    @BeforeEach
    void registrosDaAna() {
        ana = novaConta("ana");
        diario = novoDiario(ana, hoje(), "Da Ana");
        lembrete = novoLembrete(ana, hoje(), ",\"tipoRecorrencia\":\"DIARIA\"");
        dia = pedir("GET", "/lembretes/instancias/hoje", ana).espera(200)
                .json().get(0).path("instanciaId").asLong();
    }

    private String caminho(Regra regra) {
        return regra.caminho()
                .replace("{cliente}", ana.clienteId().toString())
                .replace("{diario}", diario.toString())
                .replace("{lembrete}", lembrete.toString())
                .replace("{dia}", dia.toString());
    }

    @ParameterizedTest
    @MethodSource("regras")
    void semTokenValidoResponde401(Regra regra) {
        var antes = fotoDoBanco();
        for (String autorizacao : new String[]{null, "Bearer inventado", "Bearer " + ana.token() + "x", ana.token()}) {
            pedir(regra.metodo(), caminho(regra), autorizacao, regra.corpo()).espera(401);
        }
        assertEquals(antes, fotoDoBanco());
    }

    @ParameterizedTest
    @MethodSource("regras")
    void donaDosRegistros(Regra regra) {
        pedir(regra.metodo(), caminho(regra), ana, regra.corpo()).espera(regra.dona());
    }

    @ParameterizedTest
    @MethodSource("regras")
    void outroUsuarioNaoMudaNadaDaAna(Regra regra) {
        Conta bia = novaConta("bia");
        var antes = dadosDaAna();
        pedir(regra.metodo(), caminho(regra), bia, regra.corpo()).espera(regra.outro());
        assertEquals(antes, dadosDaAna());
    }

    @ParameterizedTest
    @MethodSource("regras")
    void admin(Regra regra) {
        Conta admin = novoAdmin();
        var antes = fotoDoBanco();
        pedir(regra.metodo(), caminho(regra), admin, regra.corpo()).espera(regra.admin());
        if (regra.admin() == 403) assertEquals(antes, fotoDoBanco());
    }

    @Test
    void todosOsEndpointsEstaoNaTabela() {
        Set<String> conhecidos = Stream.concat(PUBLICOS.stream(), regras()
                        .map(r -> r.toString().replaceAll("\\?.*", "").replace("/diario/1", "/diario/{}")))
                .map(AcessoTest::semNomes).collect(Collectors.toCollection(TreeSet::new));

        Set<String> existentes = new TreeSet<>();
        enderecos.getHandlerMethods().forEach((info, metodo) -> {
            if (!metodo.getBeanType().getName().startsWith("com.projeto")) return;
            info.getMethodsCondition().getMethods().forEach(verbo ->
                    info.getPatternValues().forEach(p -> existentes.add(semNomes(verbo + " " + p))));
        });
        assertEquals(existentes, conhecidos);
    }

    private static String semNomes(String endereco) {
        return endereco.replaceAll("\\{\\w*}", "{}");
    }

    private List<String> dadosDaAna() {
        Long id = ana.clienteId();
        return Stream.of(
                "usuarios t WHERE id = " + ana.usuarioId(),
                "clientes t WHERE id = " + id,
                "diario_sintomas t WHERE cliente_id = " + id,
                "lembrete_templates t WHERE cliente_id = " + id,
                "lembrete_instancias t WHERE template_id = " + lembrete
        ).map(t -> {
            var linhas = banco.queryForList("SELECT t::text FROM " + t + " ORDER BY id", String.class);
            assertFalse(linhas.isEmpty(), t);
            return linhas.toString();
        }).toList();
    }

    @Test
    void recusaDeRegistroAlheioExplicaOMotivo() {
        Conta bia = novaConta("bia");
        assertEquals("Você não pode atualizar registros de outro usuário.",
                pedir("PUT", "/diario/atualizar/" + diario, bia, DIARIO).espera(403).mensagem());
        assertEquals("Você não pode excluir registros de outro usuário.",
                pedir("DELETE", "/diario/delete/" + diario, bia).espera(403).mensagem());
        assertEquals("Você não tem permissão para acessar este recurso.",
                pedir("DELETE", "/lembretes/templates/" + lembrete, bia).espera(403).mensagem());
    }

    @Test
    void aPalavraBearerValeEmMaiusculasOuMinusculas() {
        for (String caminho : List.of("/clientes/me", "/clientes/me/id", "/diario/listar",
                "/lembretes/templates", "/relatorios/diario/1"))
            pedir("GET", caminho, "bearer " + ana.token(), null).espera(200);
    }

    @Test
    void tokenAntigoNaoValeQuandoOEmailPassaParaOutraConta() {
        Conta admin = novoAdmin();
        Conta bia = novaConta("bia");
        pedir("PUT", "/clientes/atualizar/" + ana.clienteId(), admin,
                "{\"email\":\"%s\"}".formatted(novoEmail("ana.nova"))).espera(200);
        pedir("PUT", "/clientes/atualizar/" + bia.clienteId(), admin,
                "{\"email\":\"%s\",\"role\":\"ADMIN\"}".formatted(ana.email())).espera(200);

        entrar(ana.email(), SENHA).espera(200); // o e-mail vale, agora para a Bia
        for (String caminho : List.of("/clientes/me", "/clientes/listagem", "/diario/listar"))
            pedir("GET", caminho, ana).espera(401);
    }

    @Test
    void enderecoInexistenteSemTokenResponde401() {
        for (String caminho : List.of("/auth/nao-existe", "/nao-existe", "/auth/"))
            assertEquals("Não autorizado", pedir("GET", caminho, (String) null, null)
                    .espera(401).json().path("error").asText());
    }

    @Test
    void verificacaoDeSaudeNaoPedeToken() {
        assertEquals("OK", pedir("GET", "/", (String) null, null).espera(200).texto());
        assertEquals("UP", pedir("GET", "/actuator/health", (String) null, null)
                .espera(200).json().path("status").asText());
    }
}
