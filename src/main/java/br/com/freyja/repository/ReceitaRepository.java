
package br.com.freyja.repository;

import br.com.freyja.model.Receita;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReceitaRepository
        extends JpaRepository<Receita, Long> {

    List<Receita>
    findByGrupo_IdAndCompetenciaGreaterThanEqualAndCompetenciaLessThanOrderByDataPrevistaAscIdAsc(
            Long grupoId,
            LocalDate inicio,
            LocalDate fim
    );

    Optional<Receita> findByReceitaRecorrente_IdAndCompetencia(
            Long receitaRecorrenteId,
            LocalDate competencia
    );

    List<Receita>
    findByReceitaRecorrente_IdAndCompetenciaGreaterThanEqualOrderByCompetenciaAsc(
            Long receitaRecorrenteId,
            LocalDate competenciaInicio
    );
}
