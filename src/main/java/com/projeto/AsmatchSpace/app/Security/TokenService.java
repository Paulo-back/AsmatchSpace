package com.projeto.AsmatchSpace.app.Security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTCreationException;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.projeto.AsmatchSpace.app.Domain.Usuario.Usuario;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Date;

@Service
public class TokenService {
    private final String secret;

    public TokenService(@Value("${api.security.token.secret}") String secret) {
        this.secret = secret;
    }

    public String gerarToken(Usuario usuario){
        try {
            var algoritmo = Algorithm.HMAC256(secret);
            return  JWT.create()
                    .withIssuer("API AsmatchSpace")//que esta gerando a api(geralmente a dona da aplicacao)
                    .withSubject(usuario.getUsername())
                    .withClaim("id", usuario.getId())
                    .withClaim("role", usuario.getRole().name())
                    .withIssuedAt(Instant.now())
                    .withExpiresAt(dataExpiracao())
                    .sign(algoritmo);
        } catch (JWTCreationException exception){
            throw new RuntimeException("Erro ao gerar token jwt",exception);
            // Invalid Signing configuration / Couldn't convert Claims.
        }
    }
    public String getSubject(String tokenJWT){
        try {
            var algoritmo = Algorithm.HMAC256(secret);
            return  JWT.require(algoritmo)
                    .withIssuer("API AsmatchSpace")
                    .build()
                    .verify(tokenJWT)
                    .getSubject();
        } catch (JWTVerificationException exception){
            throw new RuntimeException("Token JWT inválido ou expirado", exception);
        }

    }

    public Long getUserId(String tokenJWT){
        try {
            var algoritmo = Algorithm.HMAC256(secret);
            var decoded = JWT.require(algoritmo)
                    .withIssuer("API AsmatchSpace")
                    .build()
                    .verify(tokenJWT);

            return decoded.getClaim("id").asLong();
        } catch (JWTVerificationException exception){
            throw new RuntimeException("Token JWT inválido ou expirado", exception);
        }
    }

    public Instant getIssuedAt(String tokenJWT) {
        try {
            var algoritmo = Algorithm.HMAC256(secret);
            var decoded = JWT.require(algoritmo)
                    .withIssuer("API AsmatchSpace")
                    .build()
                    .verify(tokenJWT);

            Date iat = decoded.getIssuedAt();
            return iat != null ? iat.toInstant() : null;
        } catch (JWTVerificationException exception) {
            throw new RuntimeException("Token JWT inválido ou expirado", exception);
        }
    }



    private Instant dataExpiracao() {
        return LocalDateTime.now().plusDays(7).toInstant(ZoneOffset.of("-03:00"));
    }
}
