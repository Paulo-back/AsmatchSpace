package com.projeto.AsmatchSpace.app.Controller;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.ClienteService;
import com.projeto.AsmatchSpace.app.Domain.Diario.DiarioSintoma;
import com.projeto.AsmatchSpace.app.Domain.Diario.DiarioSintomaService;
import com.projeto.AsmatchSpace.app.Domain.Diario.PDF.DiarioSintomaPdfBuilder;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/relatorios")
@RequiredArgsConstructor
public class RelatorioController {

    private final DiarioSintomaService diarioService;
    private final ClienteService clienteService;


    @GetMapping("/diario/{meses}")
    public ResponseEntity<?> gerarPdf(
            @PathVariable int meses,
            @AuthenticationPrincipal Usuario usuario) {

        Cliente cliente = clienteService.buscarPorUsuario(usuario.getId());

        // 🔎 Busca apenas dados do cliente logado
        List<DiarioSintoma> dados =
                diarioService.buscarUltimosMeses(
                        cliente.getId(), meses);

        if (dados.isEmpty()) {
            return ResponseEntity
                    .status(HttpStatus.NO_CONTENT)
                    .body("Não há registros para este período.");
        }

        byte[] pdf =
                DiarioSintomaPdfBuilder.build(
                        dados, meses);

        return ResponseEntity.ok()
                .header("Content-Disposition",
                        "attachment; filename=diario_sintomas.pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
