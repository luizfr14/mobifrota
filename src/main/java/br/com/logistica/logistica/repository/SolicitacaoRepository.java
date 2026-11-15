package br.com.logistica.logistica.repository;
import br.com.logistica.logistica.model.Solicitacao;
import br.com.logistica.logistica.model.enums.StatusSolicitacao;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
public interface SolicitacaoRepository extends JpaRepository<Solicitacao,Long> {
 List<Solicitacao> findByMotoristaIdAndStatusIn(Long motoristaId, Collection<StatusSolicitacao> statuses);
 List<Solicitacao> findByDespachadaEmGreaterThanEqual(java.time.LocalDateTime inicio);
 List<Solicitacao> findByConcluidaEmGreaterThanEqual(java.time.LocalDateTime inicio);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select s from Solicitacao s where s.id = :id")
 Optional<Solicitacao> findByIdForUpdate(@Param("id") Long id);
}
