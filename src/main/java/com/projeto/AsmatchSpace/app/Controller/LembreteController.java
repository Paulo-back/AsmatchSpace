package com.projeto.AsmatchSpace.app.Controller;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.ClienteService;
import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.Lembrete.*;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/lembretes")
public class LembreteController {

    @Autowired private LembreteService lembreteService;
    @Autowired private ClienteService clienteService;

    // ---- Templates ----

    @PostMapping("/templates")
    @Transactional
    public ResponseEntity<DadosDetalhamentoTemplate> cadastrarTemplate(
            @RequestBody @Valid DadosCadastroLembreteTemplate dados,
            @AuthenticationPrincipal Usuario usuario) {
        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());
        var template = lembreteService.cadastrarTemplate(dados, cliente);
        return ResponseEntity.ok(new DadosDetalhamentoTemplate(template, null));
    }

    @GetMapping("/templates")
    public ResponseEntity<List<DadosDetalhamentoTemplate>> listarTemplates(
            @AuthenticationPrincipal Usuario usuario) {
        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());
        List<DadosDetalhamentoTemplate> lista = lembreteService.listarTemplates(cliente.getId());
        return ResponseEntity.ok(lista);
    }

    @GetMapping("/instancias")
    @Transactional
    public ResponseEntity<List<DadosInstanciaDoDia>> instanciasPorPeriodo(
            @RequestParam(defaultValue = "7") int diasPassados,
            @AuthenticationPrincipal Usuario usuario) {
        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());
        return ResponseEntity.ok(
                lembreteService.gerarEListarInstanciasPorPeriodo(cliente, diasPassados));
    }

    @PutMapping("/templates/{id}")
    @Transactional
    public ResponseEntity<DadosDetalhamentoTemplate> atualizarTemplate(
            @PathVariable Long id,
            @RequestBody @Valid DadosAtualizarLembreteTemplate dados,
            @AuthenticationPrincipal Usuario usuario) {
        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());
        var template = lembreteService.atualizarTemplate(id, dados, cliente);
        return ResponseEntity.ok(new DadosDetalhamentoTemplate(template, null));
    }

    @DeleteMapping("/templates/{id}")
    @Transactional
    public ResponseEntity<Void> deletarTemplate(
            @PathVariable Long id, @AuthenticationPrincipal Usuario usuario) {
        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());
        lembreteService.deletarTemplate(id, cliente);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/instancias/{id}")
    @Transactional
    public ResponseEntity<Void> deletarInstancia(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario) {
        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());
        lembreteService.deletarInstancia(id, cliente);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/instancias/{id}/futuras")
    @Transactional
    public ResponseEntity<Void> deletarInstanciaEFuturas(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario) {
        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());
        lembreteService.deletarInstanciaEFuturas(id, cliente);
        return ResponseEntity.noContent().build();
    }

    // ---- Instâncias ----


    @GetMapping("/instancias/hoje")
    @Transactional
    public ResponseEntity<List<DadosInstanciaDoDia>> instanciasDeHoje(
            @AuthenticationPrincipal Usuario usuario) {
        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());
        return ResponseEntity.ok(lembreteService.gerarEListarInstanciasDeHoje(cliente));
    }

    @PatchMapping("/instancias/{id}/status")
    @Transactional
    public ResponseEntity<Void> atualizarStatus(
            @PathVariable Long id,
            @RequestParam StatusInstancia status,
            @AuthenticationPrincipal Usuario usuario) {
        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());
        lembreteService.atualizarStatus(id, status, cliente);
        return ResponseEntity.noContent().build();
    }
}