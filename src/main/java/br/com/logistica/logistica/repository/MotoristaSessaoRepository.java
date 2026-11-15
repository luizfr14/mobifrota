package br.com.logistica.logistica.repository;

import br.com.logistica.logistica.model.MotoristaSessao;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;

public interface MotoristaSessaoRepository extends JpaRepository<MotoristaSessao,Long> {
    /**
     * Usado pelo filtro de autenticação, que roda fora de uma transação:
     * o motorista precisa vir carregado junto (senão: LazyInitializationException / HTTP 500).
     */
    @EntityGraph(attributePaths = "motorista")
    Optional<MotoristaSessao> findByTokenHashAndRevogadaEmIsNullAndExpiraEmAfter(String tokenHash, LocalDateTime agora);
    List<MotoristaSessao> findByMotoristaIdAndRevogadaEmIsNull(Long motoristaId);
    void deleteByMotoristaId(Long motoristaId);
}
