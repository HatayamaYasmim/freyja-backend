
package br.com.freyja.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "receita_recorrente_valor",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_receita_recorrente_valor_competencia",
                columnNames = {
                        "receita_recorrente_id",
                        "competencia_inicio"
                }
        )
)
public class ReceitaRecorrenteValor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "receita_recorrente_id",
            nullable = false
    )
    private ReceitaRecorrente receitaRecorrente;

    @Column(name = "competencia_inicio", nullable = false)
    private LocalDate competenciaInicio;

    @Column(
            nullable = false,
            precision = 15,
            scale = 2
    )
    private BigDecimal valor;
}
