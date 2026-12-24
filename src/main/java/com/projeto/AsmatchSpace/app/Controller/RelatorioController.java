package com.projeto.AsmatchSpace.app.Controller;

import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.Cliente;
import com.projeto.AsmatchSpace.app.Domain.CadastroUsuario.ClienteService;
import com.projeto.AsmatchSpace.app.Domain.Diario.DiarioSintoma;
import com.projeto.AsmatchSpace.app.Domain.Diario.DiarioSintomaService;
import com.projeto.AsmatchSpace.app.Domain.Diario.PDF.DiarioSintomaPdfBuilder;
import com.projeto.AsmatchSpace.app.Domain.Diario.PDF.RelatorioPdfService;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
public class RelatorioController {

    @Autowired
    private RelatorioPdfService pdfService;
    @Autowired
    private DiarioSintomaService diarioService;
    @Autowired
    private ClienteService clienteService;

    private static final Logger log = LoggerFactory.getLogger(LembreteController.class);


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
