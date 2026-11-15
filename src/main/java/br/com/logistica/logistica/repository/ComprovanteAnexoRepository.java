package br.com.logistica.logistica.repository;

import br.com.logistica.logistica.model.ComprovanteAnexo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ComprovanteAnexoRepository extends JpaRepository<ComprovanteAnexo, Long> {
    Optional<ComprovanteAnexo> findByComprovanteIdAndTipo(Long comprovanteId, ComprovanteAnexo.Tipo tipo);

    /** Só os tipos existentes por comprovante, sem carregar os bytes das imagens. */
    @Query("select a.comprovante.id, a.tipo from ComprovanteAnexo a where a.comprovante.id in :ids")
    List<Object[]> tiposPorComprovante(java.util.Collection<Long> ids);
}
