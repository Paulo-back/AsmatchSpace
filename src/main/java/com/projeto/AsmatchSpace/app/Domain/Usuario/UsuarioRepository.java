package com.projeto.AsmatchSpace.app.Domain.Usuario;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.Locale;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    /** Exato: confere o login gravado no token. Para o que a pessoa digita, use buscarPorEmail. */
    Optional<Usuario> findByLogin(String login);

    /**
     * O que a pessoa digitou, sem espaços nas pontas e em minúsculas. Feito aqui, e não no banco, para dar o
     * mesmo resultado do limite de tentativas: senão a mesma conta teria mais de um contador.
     */
    static String normalizar(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /** Recebe o e-mail normalizado; o índice usuarios_login_unico garante no máximo um resultado. */
    @Query("SELECT u FROM usuario u WHERE LOWER(u.login) = :emailNormalizado")
    Optional<Usuario> buscarPorEmail(String emailNormalizado);

    boolean existsByLoginIgnoreCase(String login);

    /** Trava a linha até o fim da transação, para contar tentativas simultâneas uma a uma. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM usuario u WHERE LOWER(u.login) = :emailNormalizado")
    Optional<Usuario> buscarPorEmailComTrava(String emailNormalizado);
}