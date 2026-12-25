package com.projeto.AsmatchSpace.app.Controller;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.*;
import com.projeto.AsmatchSpace.app.Domain.Usuario.AuthService;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Role;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;


@RestController
@RequestMapping("clientes")
@RequiredArgsConstructor
public class ClienteController {

    private final ClienteService clienteService;

    private final AuthService authService;

    @PostMapping("/cadastro")
    public ResponseEntity cadastrar(@RequestBody @Valid DadosCadastroCliente dados,
                                    UriComponentsBuilder uriBuilder) {

        var cliente = clienteService.cadastrar(dados);

        var uri = uriBuilder.path("/cadastro/{id}")
                .buildAndExpand(cliente.getId())
                .toUri();

        return ResponseEntity.created(uri)
                .body(new DadosDetalhamentoCliente(cliente));
    }

    @GetMapping("/me")
    public ResponseEntity<DadosDetalhamentoCliente> getMe(@AuthenticationPrincipal Usuario usuario) {
        var cliente = clienteService.buscarPorUsuario(usuario.getId());
        return ResponseEntity.ok(new DadosDetalhamentoCliente(cliente));
    }

    @GetMapping("/me/id")
    public ResponseEntity<Long> getMeuId(@AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(clienteService.buscarPorUsuario(usuario.getId()).getId());
    }


    @PutMapping("/atualizar")
    public ResponseEntity<DadosDetalhamentoCliente> atualizarProprioPerfil(
            @RequestBody @Valid DadosAtualizarCliente dados,
            @AuthenticationPrincipal Usuario usuario) {

        var cliente = clienteService.atualizarPerfil(usuario.getId(), dados);
        return ResponseEntity.ok(new DadosDetalhamentoCliente(cliente));
    }

    @PutMapping("/senha")
    public ResponseEntity alterarSenha(
            @RequestBody @Valid DadosAlterarSenha dados,
            @AuthenticationPrincipal Usuario usuario) {

        authService.alterarSenha(usuario.getId(), dados);
        return ResponseEntity.noContent().build();
    }

    /**
     * ADMIN apenas desativa a conta enviada; a exclusão real dele é /excluir/{id}.
     * USER exclui de vez a própria conta, seja qual for o id. É o "Excluir conta" do app:
     * o endereço continua o mesmo para valer também nas versões já instaladas.
     */
    @DeleteMapping("/inativar/{id}")
    public ResponseEntity inativar(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario) {

        if (usuario.getRole() == Role.ROLE_ADMIN) clienteService.desativar(id, usuario.getId());
        else clienteService.excluirPropriaConta(usuario.getId());

        return ResponseEntity.noContent().build();
    }

    // ---- Somente ADMIN ----

    @DeleteMapping("/excluir/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity excluir(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario) {

        clienteService.excluirComoAdmin(id, usuario.getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/listagem")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<DadosDetalhamentoAdmin>> listar(
            @PageableDefault(size = 10, sort = {"nome"}) Pageable paginacao) {

        return ResponseEntity.ok(clienteService.listar(paginacao).map(DadosDetalhamentoAdmin::new));
    }

    @PutMapping("/atualizar/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DadosDetalhamentoAdmin> atualizar(
            @PathVariable Long id,
            @RequestBody @Valid DadosAtualizarClienteAdmin dados,
            @AuthenticationPrincipal Usuario usuario) {

        var cliente = clienteService.atualizarComoAdmin(id, dados, usuario.getId());
        return ResponseEntity.ok(new DadosDetalhamentoAdmin(cliente));
    }
}
