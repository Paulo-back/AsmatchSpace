package com.projeto.AsmatchSpace.app.Controller;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.*;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Role;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import com.projeto.AsmatchSpace.app.Domain.Usuario.UsuarioRepository;
import com.projeto.AsmatchSpace.app.Security.TokenService;
import com.projeto.AsmatchSpace.app.exception.NaoEncontradoException;
import com.projeto.AsmatchSpace.app.exception.ValidacaoException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;


@RestController
@RequestMapping("clientes")
//@SecurityRequirement(name = "bearer-key")
public class ClienteController {

    @Autowired
    ClienteRepository repository;

    @Autowired
    UsuarioRepository usuarioRepository;

    @Autowired
    private ClienteService clienteService;


    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Autowired
    private TokenService tokenService;

    @PostMapping("/cadastro")
    @Transactional
    public ResponseEntity cadastrar(@RequestBody @Valid DadosCadastroCliente dados,
                                    UriComponentsBuilder uriBuilder) {

        clienteService.conferirEmailLivre(dados.email());

        var senhaCriptografada = passwordEncoder.encode(dados.senha());
        var usuario = new Usuario(dados.email(), senhaCriptografada);
        usuarioRepository.save(usuario);

        var cliente = clienteService.cadastrar(dados, usuario);

        var uri = uriBuilder.path("/cadastro/{id}")
                .buildAndExpand(cliente.getId())
                .toUri();

        return ResponseEntity.created(uri)
                .body(new DadosDetalhamentoCliente(cliente));
    }

    @GetMapping("/me")
    public ResponseEntity<DadosDetalhamentoCliente> getMe(HttpServletRequest request) {

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return ResponseEntity.status(401).body(null);
        }

        String token = header.substring(7);
        Long idUsuario = tokenService.getUserId(token);

        var cliente = repository.findByUsuarioId(idUsuario)
                .orElseThrow(() -> new NaoEncontradoException("Cliente não encontrado"));

        return ResponseEntity.ok(new DadosDetalhamentoCliente(cliente));
    }

    @GetMapping("/me/id")
    public ResponseEntity<Long> getMeuId(HttpServletRequest request) {
        String token = request.getHeader("Authorization").substring(7);
        Long usuarioId = tokenService.getUserId(token);

        Cliente cliente = repository.findByUsuarioId(usuarioId)
                .orElseThrow(() -> new NaoEncontradoException("Cliente não encontrado"));

        return ResponseEntity.ok(cliente.getId());
    }



//PADRAO
    @PutMapping("/atualizar")
    @Transactional
    public ResponseEntity<DadosDetalhamentoCliente> atualizarProprioPerfil(
            @RequestBody @Valid DadosAtualizarCliente dados,
            HttpServletRequest request) {

        String token = request.getHeader("Authorization").substring(7);
        Long idLogado = tokenService.getUserId(token);

        Cliente cliente = repository.findByUsuarioId(idLogado)
                .orElseThrow(() -> new NaoEncontradoException("Cliente não encontrado"));

        clienteService.atualizar(cliente, dados);

        return ResponseEntity.ok(new DadosDetalhamentoCliente(cliente));
    }

    @PutMapping("/senha")
    @Transactional
    public ResponseEntity alterarSenha(
            @RequestBody @Valid DadosAlterarSenha dados,
            HttpServletRequest request) {

        String token = request.getHeader("Authorization").substring(7);
        Long idLogado = tokenService.getUserId(token);

        Usuario usuario = usuarioRepository.findById(idLogado)
                .orElseThrow(() -> new NaoEncontradoException("Usuário não encontrado"));

        // Valida senha atual
        if (!passwordEncoder.matches(dados.senhaAtual(), usuario.getSenha())) {
            throw new ValidacaoException("Senha atual incorreta");
        }
        if (!dados.novaSenha().equals(dados.confirmarSenha())) {
            throw new ValidacaoException("As senhas não coincidem");
        }

        usuario.setSenha(passwordEncoder.encode(dados.novaSenha()));
        usuario.registrarTrocaDeSenha();
        return ResponseEntity.noContent().build();
    }




    @DeleteMapping("/inativar/{id}")
    @Transactional
    public ResponseEntity inativar(
            @PathVariable Long id,
            HttpServletRequest request
    ) {

        // 1 – Extrai o token do header
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return ResponseEntity.status(401).body("Token inválido ou ausente");
        }

        String token = header.substring(7);
        Long idLogado = tokenService.getUserId(token);

        // 2 – Pega a role do usuário logado
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        String role = authentication.getAuthorities()
                .stream()
                .findFirst()
                .map(GrantedAuthority::getAuthority)
                .orElse("ROLE_USER");

        // 3 – ADMIN apenas desativa a conta enviada; a exclusão real dele é /excluir/{id}
        if (role.equals("ROLE_ADMIN")) {
            repository.findById(id)
                    .orElseThrow(() -> new NaoEncontradoException("Cliente não encontrado"))
                    .inativar();
        }
        // 4 – USER exclui de vez a própria conta. É o "Excluir conta" do app:
        //     o endereço continua o mesmo para valer também nas versões já instaladas
        else {
            clienteService.excluir(repository.findByUsuarioId(idLogado)
                    .orElseThrow(() -> new NaoEncontradoException("Cliente não encontrado para o usuário logado")));
        }

        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/excluir/{id}")
    @Transactional
    public ResponseEntity excluir(
            @PathVariable Long id,
            HttpServletRequest request) {

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return ResponseEntity.status(401).body("Token inválido ou ausente");
        }

        String token = header.substring(7);
        Long idLogado = tokenService.getUserId(token);

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        String role = authentication.getAuthorities()
                .stream().findFirst()
                .map(GrantedAuthority::getAuthority)
                .orElse("ROLE_USER");

        // Exclusão real é exclusiva de ADMIN
        if (!"ROLE_ADMIN".equals(role)) {
            return ResponseEntity.status(403).build();
        }

        Cliente cliente = repository.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("Cliente não encontrado"));

        // Impede o admin de excluir a própria conta por engano
        if (cliente.getUsuario().getId().equals(idLogado)) {
            return ResponseEntity.status(400).body("Não é possível excluir a própria conta");
        }

        clienteService.excluir(cliente);

        return ResponseEntity.noContent().build();
    }



    @GetMapping("/listagem")
    public ResponseEntity<Page<?>> listar(
            @PageableDefault(size = 10, sort = {"nome"}) Pageable paginacao,
            HttpServletRequest request) {

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        String role = authentication.getAuthorities()
                .stream().findFirst()
                .map(GrantedAuthority::getAuthority)
                .orElse("ROLE_USER");

        if ("ROLE_ADMIN".equals(role)) {
            // Admin vê todos + dados completos (incluindo role e ativo)
            var page = repository.findAll(paginacao)
                    .map(DadosDetalhamentoAdmin::new);
            return ResponseEntity.ok(page);
        }

        // Usuários comuns: só ativos, só dados básicos
        var page = repository.findAllByAtivoTrue(paginacao)
                .map(DadosListagemClientes::new);
        return ResponseEntity.ok(page);
    }

    // 2 ── ATUALIZAÇÃO ADMIN

    @PutMapping("/atualizar/{id}")
    @Transactional
    public ResponseEntity<DadosDetalhamentoAdmin> atualizar(
            @PathVariable Long id,
            @RequestBody @Valid DadosAtualizarClienteAdmin dados,
            HttpServletRequest request) {

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return ResponseEntity.status(401).build();
        }

        String token    = header.substring(7);
        Long   idLogado = tokenService.getUserId(token);

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        String roleAtual = authentication.getAuthorities()
                .stream().findFirst()
                .map(GrantedAuthority::getAuthority)
                .orElse("ROLE_USER");

        if (!"ROLE_ADMIN".equals(roleAtual)) {
            return ResponseEntity.status(403).build();
        }

        Cliente cliente = repository.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("Cliente não encontrado"));

        // 1 ── Atualiza os campos com as mesmas regras do próprio usuário
        clienteService.atualizar(cliente, new DadosAtualizarCliente(
                dados.nome(),
                dados.medicamentos(),
                dados.telefone(),
                dados.sexo(),
                dados.dataNascimento(),
                dados.problema_respiratorio(),
                dados.cpf(),
                dados.alergias(),
                dados.contatoEmergencia(),
                dados.endereco()
        ));

        // 2 ── Atualiza login (email) no Usuario vinculado
        if (dados.email() != null && !dados.email().isBlank()) {
            clienteService.atualizarEmail(cliente, dados.email());
        }

        // 3 ── Atualiza role no Usuario — converte String → enum Role
        if (dados.role() != null && !dados.role().isBlank()) {
            try {
                String roleStr = dados.role().startsWith("ROLE_")
                        ? dados.role()
                        : "ROLE_" + dados.role();
                cliente.getUsuario().setRole(Role.valueOf(roleStr));
            } catch (IllegalArgumentException e) {
                // Exceção, para desfazer o que já foi alterado acima
                throw new ValidacaoException("Perfil de acesso inválido");
            }
        }

        // 4 ── Atualiza status ativo no Cliente
        if (dados.ativo() != null) {
            if (dados.ativo()) {
                cliente.reativar();
            } else {
                cliente.inativar();
            }
        }

        return ResponseEntity.ok(new DadosDetalhamentoAdmin(cliente));
    }


}




