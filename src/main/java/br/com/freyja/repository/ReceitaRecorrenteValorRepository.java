package br.com.freyja.repository;

import br.com.freyja.model.ReceitaRecorrenteValor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface ReceitaRecorrenteValorRepository
        extends JpaRepository<ReceitaRecorrenteValor, Long> {

    Optional<ReceitaRecorrenteValor>
    findFirstByReceitaRecorrente_IdAndCompetenciaInicioLessThanEqualOrderByCompetenciaInicioDesc(
            Long receitaRecorrenteId,
            LocalDate competencia
    );

    Optional<ReceitaRecorrenteValor>
    findFirstByReceitaRecorrente_IdOrderByCompetenciaInicioDesc(
            Long receitaRecorrenteId
    );
}