package br.com.logistica.logistica.repository;

import br.com.logistica.logistica.model.CentroDistribuicao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CentroDistribuicaoRepository extends JpaRepository<CentroDistribuicao, Long> {
    /** O CD em uso (o sistema trabalha com um único CD por enquanto). */
    Optional<CentroDistribuicao> findFirstByOrderByIdAsc();
}
