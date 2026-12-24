package com.projeto.AsmatchSpace.app.Domain.Usuario;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByLogin(String login);

    boolean existsByLoginIgnoreCase(String login);

    /** Trava a linha até o fim da transação, para contar tentativas simultâneas uma a uma. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM usuario u WHERE u.id = (SELECT c.usuario.id FROM Cliente c WHERE c.email = :email)")
    Optional<Usuario> buscarPorEmailDoClienteComTrava(String email);
}