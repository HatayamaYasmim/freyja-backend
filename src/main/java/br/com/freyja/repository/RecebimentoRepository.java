
package br.com.freyja.repository;

import br.com.freyja.model.Recebimento;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface RecebimentoRepository
        extends JpaRepository<Recebimento, Long> {

    List<Recebimento>
    findByReceita_IdOrderByDataRecebimentoAscIdAsc(
            Long receitaId
    );

    Optional<Recebimento> findByIdempotencyKey(
            String idempotencyKey
    );

    @Query("""
        SELECT COALESCE(SUM(r.valor), 0)
        FROM Recebimento r
        WHERE r.receita.id = :receitaId
        """)
    BigDecimal somarRecebimentosPorReceita(
            @Param("receitaId") Long receitaId
    );

    Optional<Recebimento>
    findFirstByReceita_IdOrderByDataRecebimentoDescIdDesc(
            Long receitaId
    );

    boolean existsByReceita_Id(Long receitaId);
}
