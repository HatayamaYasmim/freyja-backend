
package br.com.freyja.dto.recebimento;

import br.com.freyja.model.Recebimento;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RecebimentoResponseDTO(
        Long id,
        Long receitaId,
        BigDecimal valor,
        LocalDate dataRecebimento
) {
    public static RecebimentoResponseDTO fromEntity(
            Recebimento recebimento
    ) {
        return new RecebimentoResponseDTO(
                recebimento.getId(),
                recebimento.getReceita().getId(),
                recebimento.getValor(),
                recebimento.getDataRecebimento()
        );
    }
}
