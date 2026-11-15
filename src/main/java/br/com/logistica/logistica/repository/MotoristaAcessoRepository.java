package br.com.logistica.logistica.repository;
import br.com.logistica.logistica.model.MotoristaAcesso;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface MotoristaAcessoRepository extends JpaRepository<MotoristaAcesso,Long> {
    Optional<MotoristaAcesso> findByUsuarioIgnoreCase(String usuario);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from MotoristaAcesso a where lower(a.usuario) = lower(:usuario)")
    Optional<MotoristaAcesso> findByUsuarioForUpdate(@Param("usuario") String usuario);
    Optional<MotoristaAcesso> findByMotoristaId(Long motoristaId);
}
