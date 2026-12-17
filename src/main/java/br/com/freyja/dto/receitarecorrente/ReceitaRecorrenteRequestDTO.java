package br.com.freyja.dto.receitarecorrente;

import br.com.freyja.enums.PeriodicidadeReceita;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ReceitaRecorrenteRequestDTO(

        @NotNull @Positive
        Long grupoId,

        @NotBlank @Size(max = 255)
        String descricao,

        @NotNull
        PeriodicidadeReceita periodicidade,

        @NotNull @Min(1) @Max(31)
        Integer diaRecebimento,

        @NotNull
        LocalDate dataInicio,

        LocalDate dataFim,

        @NotNull
        @DecimalMin("0.01")
        @Digits(integer = 13, fraction = 2)
        BigDecimal valorInicial

) {}