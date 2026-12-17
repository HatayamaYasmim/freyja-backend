
package br.com.freyja.dto.receitarecorrente;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record NovaVigenciaValorRequestDTO(
        @NotNull
        LocalDate competenciaInicio,

        @NotNull
        @DecimalMin("0.01")
        @Digits(integer = 13, fraction = 2)
        BigDecimal valor
) {}
