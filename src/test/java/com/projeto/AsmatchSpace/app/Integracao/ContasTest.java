package com.projeto.AsmatchSpace.app.Integracao;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class ContasTest extends ServidorDeTeste {

    private static final String NOVA_SENHA = "Outra@123";

    private static String troca(String atual, String nova, String confirmacao) {
        return "{\"senhaAtual\":\"%s\",\"novaSenha\":\"%s\",\"confirmarSenha\":\"%s\"}"
                .formatted(atual, nova, confirmacao);
    }

    private Resposta recuperar(String caminho, String corpo) {
        return pedir("POST", "/auth/recuperar-senha/" + caminho, (String) null, corpo);
    }

    private Map<String, Object> usuario(Conta conta) {
        return banco.queryForMap("SELECT * FROM usuarios WHERE id = ?", conta.usuarioId());
    }

    // ---- Cadastro e login ----

    @Test
    void cadastroGravaUsuarioEClienteEDevolveOPerfil() {
        String email = novoEmail("ana");
        var perfil = pedir("POST", "/clientes/cadastro", (String) null, """
                {"nome":"Ana","email":"%s","telefone":"11999998888","cpf":"52998224725","senha":"%s","sexo":"F",
                 "dataNascimento":"1990-05-10","problema_respiratorio":"Asma","medicamentos":"Bombinha",
                 "contatoEmergencia":"1133334444","endereco":{"logradouro":"Rua A","bairro":"Centro",
                 "cep":"01001000","cidade":"São Paulo","uf":"SP","numero":"10"},
                 "role":"ROLE_ADMIN","ativo":false}
                """.formatted(email, SENHA)).espera(201).json();

        assertEquals("Ana", perfil.path("nome").asText());
        assertEquals("529.982.247-25", perfil.path("cpf").asText());
        assertEquals("1990-05-10", perfil.path("dataNascimento").asText());
        assertEquals("São Paulo", perfil.path("endereco").path("cidade").asText());
        assertFalse(perfil.has("senha"));

        // Papel e situação enviados no cadastro são ignorados
        var linha = banco.queryForMap("SELECT u.role, u.senha, c.ativo FROM usuarios u"
                + " JOIN clientes c ON c.usuario_id = u.id WHERE u.login = ?", email);
        assertEquals("ROLE_USER", linha.get("role"));
        assertEquals(true, linha.get("ativo"));
        assertNotEquals(SENHA, linha.get("senha"));
    }

    @Test
    void cadastroRecusadoNaoDeixaNadaNoBanco() {
        String cpfInvalido = cadastro("Ana", novoEmail("ana"), "111.111.111-11");
        assertEquals("CPF inválido",
                pedir("POST", "/clientes/cadastro", (String) null, cpfInvalido).espera(400).mensagem());
        assertEquals(0, contar("usuarios"));
        assertEquals(0, contar("clientes"));
    }

    @Test
    void emailECpfRepetidosSaoRecusados() {
        String email = novoEmail("ana");
        pedir("POST", "/clientes/cadastro", (String) null, cadastro("Ana", email, "52998224725")).espera(201);

        assertEquals("E-mail já cadastrado", pedir("POST", "/clientes/cadastro", (String) null,
                cadastro("Bia", email.toUpperCase(), "")).espera(409).mensagem());
        assertEquals("CPF já cadastrado", pedir("POST", "/clientes/cadastro", (String) null,
                cadastro("Bia", novoEmail("bia"), "529.982.247-25")).espera(409).mensagem());
        assertEquals(1, contar("usuarios"));
    }

    @Test
    void loginDevolveTokenEPapel() {
        Conta ana = novaConta("ana");
        Conta admin = novoAdmin();
        assertEquals("USER", entrar(ana.email(), SENHA).espera(200).json().path("role").asText());
        assertEquals("ADMIN", entrar(admin.email(), SENHA).espera(200).json().path("role").asText());
    }

    @Test
    void senhaErradaEEmailInexistenteRecebemAMesmaResposta() {
        Conta ana = novaConta("ana");
        String esperado = "Email ou senha incorretos";
        assertEquals(esperado, entrar(ana.email(), "errada").espera(401).mensagem());
        assertEquals(esperado, entrar(novoEmail("ninguem"), SENHA).espera(401).mensagem());
    }

    // ---- Perfil ----

    @Test
    void perfilEIdSaoOsDaContaDoToken() {
        Conta ana = novaConta("ana");
        novaConta("bia");
        assertEquals(ana.email(), pedir("GET", "/clientes/me", ana).espera(200).json().path("email").asText());
        assertEquals(ana.clienteId(), pedir("GET", "/clientes/me/id", ana).espera(200).json().asLong());
    }

    @Test
    void editarOPerfilMudaSoOsCamposEnviados() {
        Conta ana = novaConta("ana");
        Conta bia = novaConta("bia");
        pedir("PUT", "/clientes/atualizar", ana, "{\"alergias\":\"Poeira\",\"email\":\"x@x.com\"}").espera(200);

        var perfil = pedir("GET", "/clientes/me", ana).espera(200).json();
        assertEquals("Poeira", perfil.path("alergias").asText());
        assertEquals("ana", perfil.path("nome").asText());
        assertEquals(ana.email(), perfil.path("email").asText()); // e-mail não muda por aqui
        assertTrue(pedir("GET", "/clientes/me", bia).json().path("alergias").isNull());
    }

    // ---- Senha ----

    @Test
    void trocarASenhaTrocaOLoginEDerrubaOsTokensAntigos() {
        Conta ana = novaConta("ana");
        pedir("PUT", "/clientes/senha", ana, troca(SENHA, NOVA_SENHA, NOVA_SENHA)).espera(204);
        entrar(ana.email(), SENHA).espera(401);
        entrar(ana.email(), NOVA_SENHA).espera(200);

        // Há 5 segundos de tolerância; adianta a troca em vez de esperar
        banco.update("UPDATE usuarios SET senha_alterada_em = senha_alterada_em + interval '1 minute' WHERE id = ?",
                ana.usuarioId());
        pedir("GET", "/clientes/me", ana).espera(401);
    }

    @Test
    void trocaDeSenhaRecusadaNaoMudaNada() {
        Conta ana = novaConta("ana");
        var antes = usuario(ana);
        assertEquals("Senha atual incorreta", pedir("PUT", "/clientes/senha", ana,
                troca("errada", NOVA_SENHA, NOVA_SENHA)).espera(400).mensagem());
        assertEquals("As senhas não coincidem", pedir("PUT", "/clientes/senha", ana,
                troca(SENHA, NOVA_SENHA, "Diferente@1")).espera(400).mensagem());
        assertEquals(antes, usuario(ana));
    }

    @Test
    void recuperarASenhaComOCodigoEnviadoPorEmail() {
        Conta ana = novaConta("ana");
        recuperar("solicitar", "{\"email\":\"" + ana.email() + "\"}").espera(200);

        var codigo = ArgumentCaptor.forClass(String.class);
        verify(emails).enviarCodigoRecuperacao(eq(ana.email()), codigo.capture());
        String errado = codigo.getValue().equals("000000") ? "000001" : "000000";
        String pedido = "{\"email\":\"%s\",\"codigo\":\"%s\",\"novaSenha\":\"%s\"}";

        assertEquals("Código inválido ou expirado.", recuperar("redefinir",
                pedido.formatted(ana.email(), errado, NOVA_SENHA)).espera(401).mensagem());
        assertEquals(1, usuario(ana).get("codigo_tentativas")); // o erro fica gravado mesmo com a recusa

        String certo = pedido.formatted(ana.email(), codigo.getValue(), NOVA_SENHA);
        assertEquals("Senha redefinida com sucesso.", recuperar("redefinir", certo).espera(200).mensagem());
        entrar(ana.email(), NOVA_SENHA).espera(200);
        recuperar("redefinir", certo).espera(401); // o código vale uma vez
    }

    @Test
    void codigoDeixaDeValerNoQuintoErro() {
        Conta ana = novaConta("ana");
        recuperar("solicitar", "{\"email\":\"" + ana.email() + "\"}").espera(200);
        var codigo = ArgumentCaptor.forClass(String.class);
        verify(emails).enviarCodigoRecuperacao(any(), codigo.capture());
        String errado = codigo.getValue().equals("000000") ? "000001" : "000000";
        String pedido = "{\"email\":\"%s\",\"codigo\":\"%s\",\"novaSenha\":\"%s\"}";

        for (int i = 0; i < 5; i++)
            recuperar("redefinir", pedido.formatted(ana.email(), errado, NOVA_SENHA)).espera(401);
        recuperar("redefinir", pedido.formatted(ana.email(), codigo.getValue(), NOVA_SENHA)).espera(401);
        entrar(ana.email(), SENHA).espera(200);
    }

    @Test
    void codigoVencidoNaoVale() {
        Conta ana = novaConta("ana");
        recuperar("solicitar", "{\"email\":\"" + ana.email() + "\"}").espera(200);
        var codigo = ArgumentCaptor.forClass(String.class);
        verify(emails).enviarCodigoRecuperacao(any(), codigo.capture());
        banco.update("UPDATE usuarios SET codigo_expiracao = codigo_expiracao - interval '16 minutes'");
        recuperar("redefinir", "{\"email\":\"%s\",\"codigo\":\"%s\",\"novaSenha\":\"%s\"}"
                .formatted(ana.email(), codigo.getValue(), NOVA_SENHA)).espera(401);
        entrar(ana.email(), SENHA).espera(200);
    }

    @Test
    void pedirCodigoNaoRevelaSeOEmailExiste() {
        Conta ana = novaConta("ana");
        String existe = recuperar("solicitar", "{\"email\":\"" + ana.email() + "\"}").espera(200).texto();
        String desconhecido = novoEmail("ninguem");
        assertEquals(existe, recuperar("solicitar", "{\"email\":\"" + desconhecido + "\"}").espera(200).texto());
        verify(emails, never()).enviarCodigoRecuperacao(eq(desconhecido), any());
    }

    // ---- Exclusão e desativação ----

    @Test
    void usuarioExcluiAPropriaContaComDiarioELembretes() {
        Conta ana = novaConta("ana");
        Conta bia = novaConta("bia");
        for (Conta conta : List.of(ana, bia)) {
            novoDiario(conta, hoje(), "Tosse");
            novoLembrete(conta, hoje(), "");
            pedir("GET", "/lembretes/instancias/hoje", conta).espera(200);
        }

        // Mesmo com o id de outra pessoa, apaga a conta de quem pediu
        pedir("DELETE", "/clientes/inativar/" + bia.clienteId(), ana).espera(204);

        for (String tabela : List.of("usuarios", "clientes", "diario_sintomas",
                "lembrete_templates", "lembrete_instancias"))
            assertEquals(1, contar(tabela), tabela);
        pedir("GET", "/clientes/me", ana).espera(401);
        entrar(ana.email(), SENHA).espera(401);
        pedir("GET", "/clientes/me", bia).espera(200);
    }

    @Test
    void adminDesativaEReativaSemApagar() {
        Conta admin = novoAdmin();
        Conta ana = novaConta("ana");
        novoDiario(ana, hoje(), "Tosse");

        pedir("DELETE", "/clientes/inativar/" + ana.clienteId(), admin).espera(204);
        pedir("GET", "/clientes/me", ana).espera(401);
        entrar(ana.email(), SENHA).espera(403);
        assertEquals(1, contar("diario_sintomas"));

        pedir("PUT", "/clientes/atualizar/" + ana.clienteId(), admin, "{\"ativo\":true}").espera(200);
        pedir("GET", "/clientes/me", ana).espera(200);
    }

    @Test
    void adminExcluiDeVezMasNaoASiMesmo() {
        Conta admin = novoAdmin();
        Conta ana = novaConta("ana");
        novoDiario(ana, hoje(), "Tosse");

        pedir("DELETE", "/clientes/excluir/" + ana.clienteId(), admin).espera(204);
        assertEquals(1, contar("usuarios"));
        assertEquals(0, contar("diario_sintomas"));

        assertEquals("Não é possível excluir a própria conta",
                pedir("DELETE", "/clientes/excluir/" + admin.clienteId(), admin).espera(400).mensagem());
        pedir("DELETE", "/clientes/excluir/999", admin).espera(404);
        pedir("DELETE", "/clientes/inativar/999", admin).espera(404);
        assertEquals(1, contar("usuarios"));
    }

    // ---- Administração ----

    @Test
    void adminEditaDadosEmailPapelESituacao() {
        Conta admin = novoAdmin();
        Conta ana = novaConta("ana");
        String novoEmail = novoEmail("ana.nova");

        var editado = pedir("PUT", "/clientes/atualizar/" + ana.clienteId(), admin,
                "{\"nome\":\"Ana Nova\",\"email\":\"%s\",\"role\":\"ADMIN\"}".formatted(novoEmail))
                .espera(200).json();
        assertEquals("Ana Nova", editado.path("nome").asText());
        assertEquals("ADMIN", editado.path("role").asText());
        assertTrue(editado.path("ativo").asBoolean());

        pedir("GET", "/clientes/me", ana).espera(401); // o token leva o e-mail antigo
        entrar(ana.email(), SENHA).espera(401);
        assertEquals("ADMIN", entrar(novoEmail, SENHA).espera(200).json().path("role").asText());
    }

    @Test
    void edicaoDoAdminERecusadaPorInteiro() {
        Conta admin = novoAdmin();
        Conta ana = novaConta("ana");
        var antes = fotoDoBanco();
        String endereco = "/clientes/atualizar/" + ana.clienteId();

        assertEquals("Perfil de acesso inválido", pedir("PUT", endereco, admin,
                "{\"nome\":\"X\",\"role\":\"CHEFE\"}").espera(400).mensagem());
        assertEquals("E-mail já cadastrado", pedir("PUT", endereco, admin,
                "{\"nome\":\"X\",\"email\":\"%s\"}".formatted(admin.email())).espera(409).mensagem());
        pedir("PUT", "/clientes/atualizar/999", admin, "{\"nome\":\"X\"}").espera(404);
        assertEquals(antes, fotoDoBanco());
    }

    @Test
    void listagemDoAdminTrazTodosPorNomeEmPaginas() {
        Conta admin = novoAdmin();
        Conta bia = novaConta("bia");
        novaConta("carla");
        pedir("DELETE", "/clientes/inativar/" + bia.clienteId(), admin).espera(204);

        var pagina = pedir("GET", "/clientes/listagem?size=2", admin).espera(200).json();
        assertEquals(3, pagina.path("totalElements").asInt());
        assertEquals(List.of("admin", "bia"), pagina.path("content").findValuesAsText("nome"));
        assertEquals(List.of("true", "false"), pagina.path("content").findValuesAsText("ativo"));
        assertEquals(List.of("ADMIN", "USER"), pagina.path("content").findValuesAsText("role"));
    }

    @Test
    void adminNaoSeTrancaParaFora() {
        Conta admin = novoAdmin();
        Conta outro = novoAdmin();
        var antes = fotoDoBanco();
        String propria = "/clientes/atualizar/" + admin.clienteId();
        String desativar = "Peça a outro administrador para desativar a sua conta.";

        assertEquals(desativar, pedir("DELETE", "/clientes/inativar/" + admin.clienteId(), admin)
                .espera(400).mensagem());
        assertEquals(desativar, pedir("PUT", propria, admin, "{\"nome\":\"X\",\"ativo\":false}")
                .espera(400).mensagem());
        assertEquals("Peça a outro administrador para mudar o seu acesso.",
                pedir("PUT", propria, admin, "{\"nome\":\"X\",\"role\":\"USER\"}").espera(400).mensagem());
        assertEquals(antes, fotoDoBanco());

        // O painel reenvia papel e situação mesmo sem mudar: isso continua valendo
        pedir("PUT", propria, admin, "{\"nome\":\"Chefe\",\"role\":\"ADMIN\",\"ativo\":true}").espera(200);
        pedir("DELETE", "/clientes/inativar/" + outro.clienteId(), admin).espera(204);
    }

    // ---- E-mail sem diferenciar maiúsculas ----

    @Test
    void loginERecuperacaoAceitamOEmailEmMaiusculas() {
        Conta ana = novaConta("ana");
        String digitado = ana.email().toUpperCase();
        String token = entrar(digitado, SENHA).espera(200).json().path("token").asText();
        pedir("GET", "/clientes/me", "Bearer " + token, null).espera(200);
        entrar(" " + digitado + " ", SENHA).espera(200);

        recuperar("solicitar", "{\"email\":\"" + digitado + "\"}").espera(200);
        var codigo = ArgumentCaptor.forClass(String.class);
        verify(emails).enviarCodigoRecuperacao(eq(ana.email()), codigo.capture()); // o cadastrado
        recuperar("redefinir", "{\"email\":\"%s\",\"codigo\":\"%s\",\"novaSenha\":\"%s\"}"
                .formatted(digitado, codigo.getValue(), NOVA_SENHA)).espera(200);
        entrar(ana.email(), NOVA_SENHA).espera(200);
    }

    @Test
    void quemSeCadastrouComMaiusculasEntraComMinusculas() {
        String email = novoEmail("Ana.Maria");
        pedir("POST", "/clientes/cadastro", (String) null, cadastro("Ana", email, "")).espera(201);
        entrar(email.toLowerCase(), SENHA).espera(200);
    }

    @Test
    void codigoNuncaVaiParaOEmailDigitadoComLetraParecida() {
        Conta kate = novaConta("kate");
        // Sinal de Kelvin: em minúscula vira a letra k comum
        String parecido = kate.email().replace("kate", "\u212Aate");
        recuperar("solicitar", "{\"email\":\"" + parecido + "\"}").espera(200);
        verify(emails, never()).enviarCodigoRecuperacao(eq(parecido), any());
    }

    // ---- Endereço ----

    @Test
    void quemSeCadastrouSemEnderecoPodeInformarUm() {
        Conta ana = novaConta("ana");
        pedir("PUT", "/clientes/atualizar", ana, """
                {"endereco":{"logradouro":"Rua A","bairro":"Centro","cep":"01001000","cidade":"São Paulo","uf":"SP"}}
                """).espera(200);
        var endereco = pedir("GET", "/clientes/me", ana).espera(200).json().path("endereco");
        assertEquals("Rua A", endereco.path("logradouro").asText());
        assertEquals("São Paulo", endereco.path("cidade").asText());
    }
}
