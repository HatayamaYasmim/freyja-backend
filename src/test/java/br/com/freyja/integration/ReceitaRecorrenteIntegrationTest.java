
package br.com.freyja.integration;

import br.com.freyja.dto.receita.AlterarValorPrevistoRequestDTO;
import br.com.freyja.dto.receita.ReceitaResponseDTO;
import br.com.freyja.dto.receitarecorrente.NovaVigenciaValorRequestDTO;
import br.com.freyja.dto.receitarecorrente.ReceitaRecorrenteRequestDTO;
import br.com.freyja.enums.PeriodicidadeReceita;
import br.com.freyja.model.Grupo;
import br.com.freyja.repository.GrupoRepository;
import br.com.freyja.repository.ReceitaRepository;
import br.com.freyja.service.ReceitaRecorrenteService;
import br.com.freyja.service.ReceitaService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;

import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class ReceitaRecorrenteIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("freyja_test")
                    .withUsername("postgres")
                    .withPassword("postgres");

    @Autowired
    private GrupoRepository grupoRepository;

    @Autowired
    private ReceitaRepository receitaRepository;

    @Autowired
    private ReceitaRecorrenteService recorrenteService;

    @Autowired
    private ReceitaService receitaService;

    private void assertValor(
            String esperado,
            BigDecimal recebido
    ) {
        assertEquals(
                0,
                new BigDecimal(esperado).compareTo(recebido)
        );
    }

    @Test
    void devePreservarPersonalizacaoEAplicarAumentoFuturo() {
        Grupo grupo = new Grupo();
        grupo.setNome("Recorrencia " + UUID.randomUUID());
        grupo = grupoRepository.saveAndFlush(grupo);

        YearMonth inicio = YearMonth.now().plusMonths(1);
        YearMonth mesPersonalizado = inicio.plusMonths(1);
        YearMonth mesAumento = inicio.plusMonths(2);
        YearMonth ultimoMes = inicio.plusMonths(3);

        var cadastro = recorrenteService.cadastrar(
                new ReceitaRecorrenteRequestDTO(
                        grupo.getId(),
                        "Salario mensal",
                        PeriodicidadeReceita.MENSAL,
                        5,
                        inicio.atDay(1),
                        null,
                        new BigDecimal("5000.00")
                )
        );

        Long recorrenteId = cadastro.id();

        List<ReceitaResponseDTO> geradas =
                recorrenteService.gerarCompetencias(
                        recorrenteId,
                        inicio,
                        ultimoMes
                );

        assertEquals(4, geradas.size());

        ReceitaResponseDTO segunda = geradas.get(1);

        receitaService.alterarValorPrevisto(
                segunda.id(),
                segunda.version(),
                new AlterarValorPrevistoRequestDTO(
                        new BigDecimal("6000.00")
                )
        );

        var aumento = recorrenteService.adicionarVigencia(
                recorrenteId,
                new NovaVigenciaValorRequestDTO(
                        mesAumento.atDay(1),
                        new BigDecimal("5500.00")
                )
        );

        assertEquals(2, aumento.receitasAtualizadas());

        List<ReceitaResponseDTO> resultado =
                recorrenteService.gerarCompetencias(
                        recorrenteId,
                        inicio,
                        ultimoMes
                );

        assertEquals(4, resultado.size());

        assertAll(
                () -> assertValor(
                        "5000.00",
                        resultado.get(0).valorPrevisto()
                ),
                () -> assertValor(
                        "6000.00",
                        resultado.get(1).valorPrevisto()
                ),
                () -> assertValor(
                        "5500.00",
                        resultado.get(2).valorPrevisto()
                ),
                () -> assertValor(
                        "5500.00",
                        resultado.get(3).valorPrevisto()
                )
        );

        // A segunda geração deve reutilizar os registros.
        for (int i = 0; i < 4; i++) {
            assertEquals(
                    geradas.get(i).id(),
                    resultado.get(i).id()
            );
        }

        // Confirmar o estado persistido no PostgreSQL.
        var receitasPersistidas = receitaRepository
                .findByReceitaRecorrente_IdAndCompetenciaGreaterThanEqualOrderByCompetenciaAsc(
                        recorrenteId,
                        inicio.atDay(1)
                );

        assertEquals(4, receitasPersistidas.size());

        assertTrue(
                receitasPersistidas.get(1).getValorPersonalizado()
        );

        assertValor(
                "6000.00",
                receitasPersistidas.get(1).getValorPrevisto()
        );

        assertValor(
                "5500.00",
                receitasPersistidas.get(2).getValorPrevisto()
        );
    }
}
