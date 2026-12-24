package com.projeto.AsmatchSpace.app.Controller;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.ClienteRepository;
import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.ClienteService;
import com.projeto.AsmatchSpace.app.Domain.CpfValidator;
import com.projeto.AsmatchSpace.app.Domain.Diario.DiarioSintomaRepository;
import com.projeto.AsmatchSpace.app.Domain.Diario.DiarioSintomaService;
import com.projeto.AsmatchSpace.app.Domain.Diario.PDF.RelatorioPdfService;
import com.projeto.AsmatchSpace.app.Domain.Lembrete.LembreteInstanciaRepository;
import com.projeto.AsmatchSpace.app.Domain.Lembrete.LembreteService;
import com.projeto.AsmatchSpace.app.Domain.Lembrete.LembreteTemplateRepository;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Role;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import com.projeto.AsmatchSpace.app.Domain.Usuario.UsuarioRepository;
import com.projeto.AsmatchSpace.app.Security.TokenService;
import com.projeto.AsmatchSpace.app.exception.TratadorDeErros;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ErrosEValidacoesTest {

    private static final String CPF = "529.982.247-25";

    private final ClienteRepository clientes = mock(ClienteRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final DiarioSintomaRepository diarios = mock(DiarioSintomaRepository.class);
    private final LembreteTemplateRepository templates = mock(LembreteTemplateRepository.class);
    private final LembreteInstanciaRepository instancias = mock(LembreteInstanciaRepository.class);

    private final Cliente ana = new Cliente();
    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        ReflectionTestUtils.setField(ana, "id", 1L);
        ReflectionTestUtils.setField(ana, "usuario", new Usuario("ana@x.com", "hash"));
        ana.atualizarEmail("ana@x.com");

        when(clientes.findByUsuarioId(1L)).thenReturn(Optional.of(ana));
        when(clientes.findById(1L)).thenReturn(Optional.of(ana));
        when(clientes.save(any())).thenAnswer(i -> {
            ReflectionTestUtils.setField((Object) i.getArgument(0), "id", 2L);
            return i.getArgument(0);
        });
        when(diarios.findAllByClienteIdOrderByDataDescHorarioDescIdDesc(any(), any())).thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));

        var clienteService = com(new ClienteService(), "repository", clientes, "usuarioRepository", usuarios);
        var diarioService = com(new DiarioSintomaService(), "repository", diarios);
        var lembreteService = com(new LembreteService(),
                "templateRepository", templates, "instanciaRepository", instancias);

        mvc = MockMvcBuilders.standaloneSetup(
                com(new ClienteController(), "repository", clientes, "usuarioRepository", usuarios,
                        "clienteService", clienteService, "passwordEncoder", new BCryptPasswordEncoder(4)),
                com(new DiarioSintomaController(), "repository", diarios, "clienteService", clienteService,
                        "diarioService", diarioService),
                com(new LembreteController(), "lembreteService", lembreteService,
                        "clienteService", clienteService),
                com(new RelatorioController(), "pdfService", mock(RelatorioPdfService.class),
                        "diarioService", diarioService, "clienteService", clienteService)
        ).setControllerAdvice(new TratadorDeErros())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        entrarComo("ROLE_USER");
    }

    @AfterEach
    void sair() {
        SecurityContextHolder.clearContext();
    }

    private static <T> T com(T alvo, Object... campos) {
        for (int i = 0; i < campos.length; i += 2)
            ReflectionTestUtils.setField(alvo, (String) campos[i], campos[i + 1]);
        return alvo;
    }

    private static void entrarComo(String papel) {
        var logado = new Usuario("ana@x.com", "hash");
        logado.setId(1L);
        logado.setRole(Role.valueOf(papel));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(logado, null, logado.getAuthorities()));
    }

    private ResultActions pedir(MockHttpServletRequestBuilder pedido, String json) throws Exception {
        return mvc.perform(pedido.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private void recusa(int codigo, String mensagem, MockHttpServletRequestBuilder pedido, String json)
            throws Exception {
        pedir(pedido, json).andExpect(status().is(codigo)).andExpect(jsonPath("$.mensagem").value(mensagem));
    }

    private static String cadastro(String cpf) {
        return "{\"nome\":\"Bia\",\"email\":\"Bia@x.com\",\"senha\":\"12345678\",\"sexo\":\"Feminino\","
                + "\"dataNascimento\":\"1990-05-10\",\"cpf\":" + cpf + "}";
    }

    // ── E-mail e CPF ──

    @Test
    void cadastroComEmailRepetidoResponde409ENadaEGravado() throws Exception {
        when(clientes.existsByEmailIgnoreCase("Bia@x.com")).thenReturn(true);
        recusa(409, "E-mail já cadastrado", post("/clientes/cadastro"), cadastro("null"));

        when(clientes.existsByEmailIgnoreCase("Bia@x.com")).thenReturn(false);
        when(usuarios.existsByLoginIgnoreCase("Bia@x.com")).thenReturn(true);
        recusa(409, "E-mail já cadastrado", post("/clientes/cadastro"), cadastro("null"));

        verify(usuarios, never()).save(any());
        verify(clientes, never()).save(any());
    }

    @Test
    void cadastroConfereOsDigitosDoCpf() throws Exception {
        recusa(400, "CPF inválido", post("/clientes/cadastro"), cadastro("\"11111111111\""));
        recusa(400, "CPF inválido", post("/clientes/cadastro"), cadastro("\"52998224726\""));
        pedir(post("/clientes/cadastro"), cadastro("\"52998224725\"")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.cpf").value(CPF));
        pedir(post("/clientes/cadastro"), cadastro("\"\"")).andExpect(status().isCreated());
        pedir(post("/clientes/cadastro"), cadastro("null")).andExpect(status().isCreated());
    }

    @Test
    void cpfRepetidoResponde409NosDoisFormatosJaGravados() throws Exception {
        when(clientes.existsByCpfIn(List.of(CPF, "52998224725"))).thenReturn(true);
        recusa(409, "CPF já cadastrado", post("/clientes/cadastro"), cadastro("\"52998224725\""));
        recusa(409, "CPF já cadastrado", put("/clientes/atualizar"), "{\"cpf\":\"52998224725\"}");
    }

    @Test
    void edicaoGravaOCpfNoFormatoPadrao() throws Exception {
        pedir(put("/clientes/atualizar"), "{\"cpf\":\"52998224725\"}").andExpect(status().isOk());
        assertEquals(CPF, ana.getCpf());
    }

    @Test
    void cpfAntigoInvalidoNaoTravaAEdicaoEnquantoNaoMudar() throws Exception {
        ana.atualizarCpf("11111111111");
        for (String cpf : List.of("null", "\"\"", "\"11111111111\"", "\"111.111.111-11\""))
            pedir(put("/clientes/atualizar"), "{\"nome\":\"Ana\",\"cpf\":" + cpf + "}").andExpect(status().isOk());
        assertEquals("11111111111", ana.getCpf());
        verify(clientes, never()).existsByCpfIn(anyCollection());

        recusa(400, "CPF inválido", put("/clientes/atualizar"), "{\"cpf\":\"22222222222\"}");
    }

    @Test
    void validadorDeCpf() {
        assertTrue(CpfValidator.isValidCPF(CPF));
        assertTrue(CpfValidator.isValidCPF("111.444.777-35"));
        assertFalse(CpfValidator.isValidCPF("529.982.247-24"));
        assertFalse(CpfValidator.isValidCPF("5299822472"));
    }

    @Test
    void adminSegueAsMesmasRegras() throws Exception {
        entrarComo("ROLE_ADMIN");
        recusa(400, "CPF inválido", put("/clientes/atualizar/1"), "{\"cpf\":\"11111111111\"}");
        recusa(400, "E-mail inválido", put("/clientes/atualizar/1"), "{\"email\":\"semarroba\"}");
        recusa(400, "Perfil de acesso inválido", put("/clientes/atualizar/1"), "{\"role\":\"CHEFE\"}");

        when(usuarios.existsByLoginIgnoreCase("bia@x.com")).thenReturn(true);
        recusa(409, "E-mail já cadastrado", put("/clientes/atualizar/1"), "{\"email\":\"bia@x.com\"}");
        assertEquals("ana@x.com", ana.getUsuario().getLogin());

        // O próprio e-mail não conta como repetido
        when(usuarios.existsByLoginIgnoreCase("ana@x.com")).thenReturn(true);
        pedir(put("/clientes/atualizar/1"), "{\"email\":\"ana@x.com\"}").andExpect(status().isOk());
        pedir(put("/clientes/atualizar/1"), "{\"email\":\"nova@x.com\"}").andExpect(status().isOk());
        assertEquals("nova@x.com", ana.getUsuario().getLogin());
        assertEquals("nova@x.com", ana.getEmail());
    }

    // ── Exclusão de conta ──

    @Test
    void usuarioExcluiDeVezSomenteAPropriaConta() throws Exception {
        // O id enviado é ignorado: vale o dono do token
        pedir(delete("/clientes/inativar/99"), "").andExpect(status().isNoContent());
        verify(clientes).delete(ana);
        verify(usuarios).delete(ana.getUsuario());
        verify(clientes, never()).findById(any());
    }

    @Test
    void adminDesativaSemApagar() throws Exception {
        entrarComo("ROLE_ADMIN");
        pedir(delete("/clientes/inativar/1"), "").andExpect(status().isNoContent());
        assertFalse(ana.getAtivo());
        verify(clientes, never()).delete(any());
        verify(usuarios, never()).delete(any());
    }

    // ── Banco ──

    @Test
    void duplicidadeBarradaPeloBancoResponde409() throws Exception {
        doThrow(violacao("23505", "\"clientes_email_key\"")).when(clientes).save(any());
        recusa(409, "E-mail já cadastrado", post("/clientes/cadastro"), cadastro("null"));

        doThrow(violacao("23505", "\"usuarios_login_unico\"")).when(clientes).save(any());
        recusa(409, "E-mail já cadastrado", post("/clientes/cadastro"), cadastro("null"));

        reset(clientes);
        doThrow(violacao("23505", "\"clientes_cpf_key\"")).when(clientes).save(any());
        recusa(409, "CPF já cadastrado", post("/clientes/cadastro"), cadastro("null"));
    }

    @Test
    void outraFalhaDoBancoContinuaSendoErroInterno() {
        doThrow(violacao("23502", "coluna obrigatória")).when(clientes).save(any());
        assertThrows(Exception.class, () -> pedir(post("/clientes/cadastro"), cadastro("null")));
    }

    private static DataIntegrityViolationException violacao(String estado, String detalhe) {
        return new DataIntegrityViolationException("x", new SQLException(detalhe, estado));
    }

    // ── Não encontrado ──

    @Test
    void registroInexistenteResponde404() throws Exception {
        String diario = "{\"data\":\"2026-01-01\",\"horario\":\"08:00\",\"titulo\":\"t\","
                + "\"intensidade\":\"Leve\",\"descricao\":\"d\"}";
        recusa(404, "Diário não encontrado", put("/diario/atualizar/9"), diario);
        recusa(404, "Diário não encontrado", delete("/diario/delete/9"), "");
        recusa(404, "Template não encontrado", delete("/lembretes/templates/9"), "");
        recusa(404, "Instância não encontrada", delete("/lembretes/instancias/9"), "");
        recusa(404, "Instância não encontrada", patch("/lembretes/instancias/9/status?status=CONCLUIDO"), "");

        entrarComo("ROLE_ADMIN");
        recusa(404, "Cliente não encontrado", put("/clientes/atualizar/9"), "{}");
        recusa(404, "Cliente não encontrado", delete("/clientes/excluir/9"), "");
        recusa(404, "Cliente não encontrado", delete("/clientes/inativar/9"), "");

        when(clientes.findByUsuarioId(1L)).thenReturn(Optional.empty());
        recusa(404, "Cliente não encontrado", get("/clientes/me"), "");
    }

    // ── Limites ──

    @Test
    void periodoDosLembretesVaiDeZeroA365() throws Exception {
        for (int dias : new int[]{-1, 366, Integer.MAX_VALUE, Integer.MIN_VALUE})
            recusa(400, "diasPassados deve estar entre 0 e 365",
                    get("/lembretes/instancias?diasPassados=" + dias), "");
        verifyNoInteractions(templates, instancias);
        for (int dias : new int[]{0, 7, 60, 365})
            pedir(get("/lembretes/instancias?diasPassados=" + dias), "").andExpect(status().isOk());
    }

    @Test
    void periodoDoPdfVaiDe1A12Meses() throws Exception {
        for (int meses : new int[]{0, -1, 13})
            recusa(400, "O período em meses deve estar entre 1 e 12", get("/relatorios/diario/" + meses), "");
        for (int meses : new int[]{1, 12})
            pedir(get("/relatorios/diario/" + meses), "").andExpect(status().isNoContent());
    }

    @Test
    void paginaDoDiarioVaiDe1A100Registros() throws Exception {
        for (int size : new int[]{0, 101})
            recusa(400, "size deve estar entre 1 e 100", get("/diario/listar?size=" + size), "");
        pedir(get("/diario/listar?page=-1"), "").andExpect(status().isBadRequest());
        verifyNoInteractions(diarios);
        for (int size : new int[]{1, 50, 100})
            pedir(get("/diario/listar?size=" + size), "").andExpect(status().isOk());
    }

    // ── Token ──

    @Test
    void mensagemDeErroNaoLevaOToken() {
        var servico = com(new TokenService(), "secret", "segredo");
        var erro = assertThrows(RuntimeException.class, () -> servico.getUserId("abc.def.ghi"));
        assertFalse(erro.getMessage().contains("abc"));
        assertThrows(RuntimeException.class, () -> servico.getSubject("abc.def.ghi"));
        assertThrows(RuntimeException.class, () -> servico.getIssuedAt("abc.def.ghi"));
    }
}
