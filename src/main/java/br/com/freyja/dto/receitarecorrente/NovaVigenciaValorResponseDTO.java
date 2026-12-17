
package br.com.freyja.dto.receitarecorrente;

import java.math.BigDecimal;
import java.time.LocalDate;

public record NovaVigenciaValorResponseDTO(
        Long receitaRecorrenteId,
        LocalDate competenciaInicio,
        BigDecimal valor,
        int receitasAtualizadas
) {}
