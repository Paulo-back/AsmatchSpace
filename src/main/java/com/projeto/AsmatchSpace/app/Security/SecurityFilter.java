package com.projeto.AsmatchSpace.app.Security;


import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import com.projeto.AsmatchSpace.app.Domain.Usuario.UsuarioRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;

@Component
public class SecurityFilter extends OncePerRequestFilter {
    @Autowired
    private TokenService tokenService;
    @Autowired
    private UsuarioRepository repository;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String tokenJWT = recuperarToken(request);

        if (tokenJWT != null) {
            SecurityContextHolder.clearContext();
            Usuario usuario = usuarioDoToken(tokenJWT);
            if (usuario != null) {
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(usuario, null, usuario.getAuthorities()));
            }
        }

        filterChain.doFilter(request, response);
    }

    private String recuperarToken(HttpServletRequest request) {
        var auth = request.getHeader("Authorization");
        if (auth != null && auth.toLowerCase().startsWith("bearer ")) {
            return auth.substring(7).trim();
        }
        return null;
    }

    /**
     * O dono do token, ou null se o token ou a conta não valem mais (a resposta será 401).
     * Falha do banco não é tratada aqui de propósito: vira 5xx, para o app não encerrar a sessão.
     */
    private Usuario usuarioDoToken(String tokenJWT) {
        String login;
        Long id;
        Instant emitidoEm;
        try {
            login = tokenService.getSubject(tokenJWT);
            id = tokenService.getUserId(tokenJWT);
            emitidoEm = tokenService.getIssuedAt(tokenJWT);
        } catch (RuntimeException e) {
            return null; // token inválido ou expirado
        }

        // Recusa contas desativadas e tokens emitidos antes da última troca de senha.
        // O id também precisa bater: o e-mail do token pode ter passado para outra conta
        return repository.findByLogin(login)
                .filter(usuario -> usuario.getId().equals(id))
                .filter(Usuario::contaAtiva)
                .filter(usuario -> !emitidoAntesDaTrocaDeSenha(emitidoEm, usuario))
                .orElse(null);
    }

    private boolean emitidoAntesDaTrocaDeSenha(Instant iat, Usuario usuario) {
        var senhaAlteradaEm = usuario.getSenhaAlteradaEm();
        if (senhaAlteradaEm == null) return false; // nunca trocou desde a feature

        if (iat == null) return false; // token antigo, sem iat — não invalida

        // Converte a troca de senha (gravada em horário de SP) para Instant
        var trocaInstant = senhaAlteradaEm
                .atZone(java.time.ZoneId.of("America/Sao_Paulo"))
                .toInstant();

        // Margem de 5s: o iat trunca para segundos, e login logo após a troca
        // pode gerar token no mesmo segundo — sem margem, seria falso positivo
        return iat.isBefore(trocaInstant.minusSeconds(5));
    }

}

