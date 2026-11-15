package br.com.logistica.logistica.repository;
import br.com.logistica.logistica.model.ParadaViagem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import br.com.logistica.logistica.model.StatusParadaViagem;
public interface ParadaViagemRepository extends JpaRepository<ParadaViagem, Long> {
    List<ParadaViagem> findBySolicitacaoIdOrderByOrdemAsc(Long solicitacaoId);
    Optional<ParadaViagem> findFirstBySolicitacaoIdAndStatusOrderByOrdemAsc(Long solicitacaoId, StatusParadaViagem status);
    void deleteBySolicitacaoId(Long solicitacaoId);
}
