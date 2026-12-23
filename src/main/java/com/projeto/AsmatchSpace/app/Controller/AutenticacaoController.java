package com.projeto.AsmatchSpace.app.Controller;

import com.projeto.AsmatchSpace.app.Domain.Usuario.DadosAutenticacao;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import com.projeto.AsmatchSpace.app.Security.DadosTokenJWT;
import com.projeto.AsmatchSpace.app.Security.LimitadorDeTentativas;
import com.projeto.AsmatchSpace.app.Security.TokenService;
import com.projeto.AsmatchSpace.app.exception.ContaDesativadaException;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/login")
public class AutenticacaoController {

    private final AuthenticationManager manager;
    private final TokenService tokenService;
    private final LimitadorDeTentativas limitador;

    public AutenticacaoController(AuthenticationManager manager,
                                  TokenService tokenService,
                                  LimitadorDeTentativas limitador) {
        this.manager = manager;
        this.tokenService = tokenService;
        this.limitador = limitador;
    }

    @PostMapping
    public ResponseEntity efetuarLogin(@RequestBody @Valid DadosAutenticacao dados) {
        limitador.registrarTentativaDeLogin(dados.login());

        var authenticationToken = new UsernamePasswordAuthenticationToken(
                dados.login(), dados.senha());
        var authentication = manager.authenticate(authenticationToken);
        limitador.registrarLoginComSucesso(dados.login());

        var usuario = (Usuario) authentication.getPrincipal();

        // ✅ Bloqueia login de contas desativadas
        if (!usuario.getCliente().getAtivo()) {
            throw new ContaDesativadaException();
        }

        var tokenJWT = tokenService.gerarToken(usuario);

        String role = usuario.getAuthorities()
                .stream()
                .findFirst()
                .map(a -> a.getAuthority().replace("ROLE_", ""))
                .orElse("USER");

        return ResponseEntity.ok(new DadosTokenJWT(tokenJWT, role));
    }

}
