package br.com.logistica.logistica.repository;

import br.com.logistica.logistica.model.Usuario;
import br.com.logistica.logistica.model.enums.PerfilUsuario;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByEmailIgnoreCase(String email);

    /** Trava a linha durante o login para contar tentativas erradas sem condição de corrida. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where lower(u.email) = lower(:email)")
    Optional<Usuario> findByEmailForUpdate(@Param("email") String email);

    long countByPerfilAndAtivoTrue(PerfilUsuario perfil);
}
