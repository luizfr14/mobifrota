package br.com.logistica.logistica.repository;
import br.com.logistica.logistica.model.RastreamentoPosicao;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.List;
public interface RastreamentoPosicaoRepository extends JpaRepository<RastreamentoPosicao,Long> {
    Optional<RastreamentoPosicao> findFirstBySolicitacaoIdAndMotoristaIdOrderByRecebidaEmDesc(Long solicitacaoId, Long motoristaId);
    Optional<RastreamentoPosicao> findFirstBySolicitacaoIdOrderByRecebidaEmDesc(Long solicitacaoId);
    List<RastreamentoPosicao> findBySolicitacaoIdOrderByRecebidaEmAsc(Long solicitacaoId);
}
