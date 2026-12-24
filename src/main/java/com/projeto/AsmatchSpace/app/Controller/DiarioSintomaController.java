package com.projeto.AsmatchSpace.app.Controller;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.ClienteService;
import com.projeto.AsmatchSpace.app.Domain.Diario.*;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import com.projeto.AsmatchSpace.app.Domain.Limite;
import com.projeto.AsmatchSpace.app.exception.NaoEncontradoException;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/diario")
public class DiarioSintomaController {

    private static final int TAMANHO_MAXIMO_DA_PAGINA = 100;

    @Autowired
    private DiarioSintomaRepository repository;
    @Autowired
    private ClienteService clienteService;

    @Autowired
    private DiarioSintomaService diarioService;

    // ---- CADASTRAR ---- //
    @PostMapping("/cadastro")
    @Transactional
    public ResponseEntity cadastrar(@RequestBody @Valid DadosCadastroDiario dados, @AuthenticationPrincipal Usuario usuario) {
        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());

        var diario = diarioService.cadastrar(dados, cliente);
        return ResponseEntity.ok(new DadosDetalhamentoDiario(diario));
    }

    // ---- LISTAR ---- //
    @GetMapping("/listar")
    public ResponseEntity<Page<DadosListagemDiario>> listar(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @AuthenticationPrincipal Usuario usuario) {

        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());

        Limite.conferir("page", page, 0, Integer.MAX_VALUE);
        Limite.conferir("size", size, 1, TAMANHO_MAXIMO_DA_PAGINA);
        Pageable pageable = PageRequest.of(page, size);
        Page<DadosListagemDiario> resultado = diarioService.listar(cliente.getId(), pageable);

        return ResponseEntity.ok(resultado);
    }

    // ---- ATUALIZAR ---- //
    @PutMapping("/atualizar/{id}")  // ou @PutMapping("/atualizar/{id}") se quiser manter o nome
    @Transactional
    public ResponseEntity<?> atualizar(
            @PathVariable Long id,
            @RequestBody @Valid DadosAtualizarDiario dados,
            @AuthenticationPrincipal Usuario usuario) {

        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());

        var diario = repository.findById(id)
                .orElseThrow(() -> new NaoEncontradoException("Diário não encontrado"));

        // Impede atualizar registro de outro cliente
        if (!diario.getCliente().getId().equals(cliente.getId())) {
            return ResponseEntity.status(403)
                    .body("Você não pode atualizar registros de outro usuário.");
        }


        diario.atualizarInformacoes(dados);

        return ResponseEntity.ok(new DadosDetalhamentoDiario(diario));
    }

    // ---- DELETAR ---- //
    @DeleteMapping("/delete/{id}")
    @Transactional
    public ResponseEntity deletar(@PathVariable Long id, @AuthenticationPrincipal Usuario usuario) {
        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());

        diarioService.deletar(id, cliente);
        return ResponseEntity.noContent().build();
    }
}


