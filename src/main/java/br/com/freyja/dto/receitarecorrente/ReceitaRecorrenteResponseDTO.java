package br.com.freyja.dto.receitarecorrente;

import br.com.freyja.model.ReceitaRecorrente;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ReceitaRecorrenteResponseDTO(
        Long id,
        Long grupoId,
        String descricao,
        String periodicidade,
        Integer diaRecebimento,
        LocalDate dataInicio,
        LocalDate dataFim,
        BigDecimal valorAtual,
        Boolean ativa,
        Long version
) {
    public static ReceitaRecorrenteResponseDTO fromEntity(
            ReceitaRecorrente receita,
            BigDecimal valor
    ) {
        return new ReceitaRecorrenteResponseDTO(
                receita.getId(),
                receita.getGrupo().getId(),
                receita.getDescricao(),
                receita.getPeriodicidade().name(),
                receita.getDiaRecebimento(),
                receita.getDataInicio(),
                receita.getDataFim(),
                valor,
                receita.getAtiva(),
                receita.getVersion()
        );
    }
}