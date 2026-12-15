
package br.com.freyja.integration;

import br.com.freyja.dto.recebimento.RegistrarRecebimentoRequestDTO;
import br.com.freyja.dto.receita.ReceitaResponseDTO;
import br.com.freyja.enums.StatusReceita;
import br.com.freyja.model.Grupo;
import br.com.freyja.model.Receita;
import br.com.freyja.model.Recebimento;
import br.com.freyja.repository.GrupoRepository;
import br.com.freyja.repository.ReceitaRepository;
import br.com.freyja.repository.RecebimentoRepository;
import br.com.freyja.service.RecebimentoService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;

import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class RecebimentoIntegrationTest {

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
    private RecebimentoRepository recebimentoRepository;

    @Autowired
    private RecebimentoService service;

    private static final LocalDate DATA =
            LocalDate.of(2026, 11, 5);

    private RegistrarRecebimentoRequestDTO request(
            String valor,
            LocalDate data
    ) {
        return new RegistrarRecebimentoRequestDTO(
                new BigDecimal(valor),
                data
        );
    }

    private void assertValor(String esperado, BigDecimal atual) {
        assertEquals(
                0,
                new BigDecimal(esperado).compareTo(atual)
        );
    }

    @Test
    void deveReceberEmPartesEImpedirRetryDuplicado() {

        // Criar dados exclusivos deste teste.
        Grupo grupo = new Grupo();
        grupo.setNome("Grupo teste recebimento");
        grupo = grupoRepository.save(grupo);

        Receita receita = new Receita();
        receita.setGrupo(grupo);
        receita.setDescricao("Salário de teste");
        receita.setValorPrevisto(new BigDecimal("5000.00"));
        receita.setValorRecebido(BigDecimal.ZERO);
        receita.setCompetencia(LocalDate.of(2026, 11, 1));
        receita.setDataPrevista(DATA);
        receita.setStatus(StatusReceita.PENDENTE);

        receita = receitaRepository.saveAndFlush(receita);

        Long receitaId = receita.getId();
        Long versaoInicial = receita.getVersion();

        String chavePrimeiro = UUID.randomUUID().toString();
        String chaveSegundo = UUID.randomUUID().toString();

        // Primeiro recebimento: R$ 2.000.
        var primeiroRequest = request("2000.00", DATA);

        ReceitaResponseDTO primeiro = service.registrar(
                receitaId,
                versaoInicial,
                primeiroRequest,
                chavePrimeiro
        );

        assertEquals(StatusReceita.PARCIAL, primeiro.status());
        assertValor("2000.00", primeiro.valorRecebido());

        // Segundo recebimento: R$ 3.000.
        ReceitaResponseDTO segundo = service.registrar(
                receitaId,
                primeiro.version(),
                request("3000.00", LocalDate.of(2026, 11, 10)),
                chaveSegundo
        );

        assertEquals(StatusReceita.RECEBIDA, segundo.status());
        assertValor("5000.00", segundo.valorRecebido());

        // Retry da primeira operação com chave e versão antigas.
        ReceitaResponseDTO retry = service.registrar(
                receitaId,
                versaoInicial,
                primeiroRequest,
                chavePrimeiro
        );

        assertEquals(StatusReceita.RECEBIDA, retry.status());
        assertValor("5000.00", retry.valorRecebido());

        // Consultar novamente o banco.
        Receita salva = receitaRepository.findById(receitaId)
                .orElseThrow();

        List<Recebimento> historico =
                recebimentoRepository
                        .findByReceita_IdOrderByDataRecebimentoAscIdAsc(
                                receitaId
                        );

        assertAll(
                () -> assertEquals(2, historico.size()),
                () -> assertEquals(StatusReceita.RECEBIDA, salva.getStatus()),
                () -> assertValor("5000.00", salva.getValorRecebido()),
                () -> assertEquals(
                        LocalDate.of(2026, 11, 10),
                        salva.getDataRecebimento()
                ),
                () -> assertEquals(
                        versaoInicial + 2,
                        salva.getVersion()
                ),
                () -> assertEquals(
                        segundo.version(),
                        retry.version()
                )
        );

        assertValor(
                "5000.00",
                recebimentoRepository
                        .somarRecebimentosPorReceita(receitaId)
        );
    }
}
