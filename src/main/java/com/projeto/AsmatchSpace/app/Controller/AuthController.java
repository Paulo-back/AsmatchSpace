package com.projeto.AsmatchSpace.app.Controller;

import com.projeto.AsmatchSpace.app.Domain.Usuario.AuthService;
import com.projeto.AsmatchSpace.app.Domain.Usuario.RedefinirSenhaComCodigoRequest;
import com.projeto.AsmatchSpace.app.Domain.Usuario.SolicitarCodigoRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/recuperar-senha/solicitar")
    public ResponseEntity<?> solicitarCodigo(@RequestBody @Valid SolicitarCodigoRequest req) {
        authService.solicitarCodigoRecuperacao(req.email());
        return ResponseEntity.ok(mensagem("Se o email estiver cadastrado, um código foi enviado."));
    }

    @PostMapping("/recuperar-senha/redefinir")
    public ResponseEntity<?> redefinirSenha(@RequestBody @Valid RedefinirSenhaComCodigoRequest req) {
        return authService.redefinirSenhaComCodigo(req)
                ? ResponseEntity.ok(mensagem("Senha redefinida com sucesso."))
                : ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(mensagem("Código inválido ou expirado."));
    }

    private static Map<String, String> mensagem(String texto) {
        return Map.of("mensagem", texto);
    }
}