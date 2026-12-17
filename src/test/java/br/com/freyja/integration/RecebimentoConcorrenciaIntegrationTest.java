
package br.com.freyja.integration;

import br.com.freyja.dto.recebimento.RegistrarRecebimentoRequestDTO;
import br.com.freyja.dto.receita.ReceitaResponseDTO;
import br.com.freyja.enums.StatusReceita;
import br.com.freyja.exception.BusinessConflictException;
import br.com.freyja.model.Grupo;
import br.com.freyja.model.Receita;
import br.com.freyja.repository.GrupoRepository;
import br.com.freyja.repository.RecebimentoRepository;
import br.com.freyja.repository.ReceitaRepository;
import br.com.freyja.service.RecebimentoIdempotenciaFacade;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class RecebimentoConcorrenciaIntegrationTest {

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
    private RecebimentoIdempotenciaFacade facade;

    private static final LocalDate DATA =
            LocalDate.of(2026, 11, 5);

    private record Resultado(
            ReceitaResponseDTO resposta,
            RuntimeException erro
    ) {}

    private Receita criarReceita() {
        Grupo grupo = new Grupo();
        grupo.setNome("Teste concorrencia " + UUID.randomUUID());
        grupo = grupoRepository.save(grupo);

        Receita receita = new Receita();
        receita.setGrupo(grupo);
        receita.setDescricao("Receita teste concorrencia");
        receita.setValorPrevisto(new BigDecimal("3000.00"));
        receita.setValorRecebido(BigDecimal.ZERO);
        receita.setCompetencia(LocalDate.of(2026, 11, 1));
        receita.setDataPrevista(DATA);
        receita.setStatus(StatusReceita.PENDENTE);

        return receitaRepository.saveAndFlush(receita);
    }

    private RegistrarRecebimentoRequestDTO request() {
        return new RegistrarRecebimentoRequestDTO(
                new BigDecimal("2000.00"),
                DATA
        );
    }

    private List<Resultado> executarConcorrentes(
            Long receitaId,
            Long versao,
            String chaveA,
            String chaveB
    ) throws Exception {

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch prontas = new CountDownLatch(2);
        CountDownLatch iniciar = new CountDownLatch(1);

        try {
            Callable<Resultado> tarefaA = () -> executar(
                    receitaId, versao, chaveA, prontas, iniciar
            );

            Callable<Resultado> tarefaB = () -> executar(
                    receitaId, versao, chaveB, prontas, iniciar
            );

            Future<Resultado> futuroA = executor.submit(tarefaA);
            Future<Resultado> futuroB = executor.submit(tarefaB);

            assertTrue(
                    prontas.await(10, TimeUnit.SECONDS),
                    "As duas threads devem estar prontas"
            );

            iniciar.countDown();

            return List.of(
                    futuroA.get(20, TimeUnit.SECONDS),
                    futuroB.get(20, TimeUnit.SECONDS)
            );

        } finally {
            iniciar.countDown();
            executor.shutdownNow();
        }
    }

    private Resultado executar(
            Long receitaId,
            Long versao,
            String chave,
            CountDownLatch prontas,
            CountDownLatch iniciar
    ) throws InterruptedException {

        prontas.countDown();
        iniciar.await();

        try {
            ReceitaResponseDTO resposta = facade.registrar(
                    receitaId,
                    versao,
                    request(),
                    chave
            );

            return new Resultado(resposta, null);

        } catch (RuntimeException ex) {
            return new Resultado(null, ex);
        }
    }

    private void validarFalhasConhecidas(List<Resultado> resultados) {
        resultados.stream()
                .map(Resultado::erro)
                .filter(erro -> erro != null)
                .forEach(erro -> assertTrue(
                        erro instanceof BusinessConflictException
                                || erro instanceof DataIntegrityViolationException
                                || erro instanceof ObjectOptimisticLockingFailureException,
                        "Exceção inesperada: " + erro
                ));
    }

    private void validarPersistencia(
            Long receitaId,
            Long versaoInicial
    ) {
        Receita salva = receitaRepository.findById(receitaId)
                .orElseThrow();

        assertAll(
                () -> assertEquals(
                        StatusReceita.PARCIAL,
                        salva.getStatus()
                ),
                () -> assertEquals(
                        0,
                        new BigDecimal("2000.00")
                                .compareTo(salva.getValorRecebido())
                ),
                () -> assertEquals(
                        versaoInicial + 1,
                        salva.getVersion()
                ),
                () -> assertEquals(
                        1,
                        recebimentoRepository
                                .findByReceita_IdOrderByDataRecebimentoAscIdAsc(
                                        receitaId
                                ).size()
                ),
                () -> assertEquals(
                        0,
                        new BigDecimal("2000.00").compareTo(
                                recebimentoRepository
                                        .somarRecebimentosPorReceita(
                                                receitaId
                                        )
                        )
                )
        );
    }

    @Test
    void mesmaChaveNaoDeveDuplicarRecebimento()
            throws Exception {

        Receita receita = criarReceita();

        String chave = UUID.randomUUID().toString();

        List<Resultado> resultados = executarConcorrentes(
                receita.getId(),
                receita.getVersion(),
                chave,
                chave
        );

        long sucessos = resultados.stream()
                .filter(r -> r.resposta() != null)
                .count();

        assertTrue(
                sucessos >= 1,
                "Pelo menos uma requisição deve ser confirmada"
        );

        validarFalhasConhecidas(resultados);
        validarPersistencia(receita.getId(), receita.getVersion());

        assertTrue(
                recebimentoRepository.findByIdempotencyKey(chave)
                        .isPresent()
        );
    }

    @Test
    void chavesDiferentesNaoDevemIgnorarVersao()
            throws Exception {

        Receita receita = criarReceita();

        List<Resultado> resultados = executarConcorrentes(
                receita.getId(),
                receita.getVersion(),
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString()
        );

        long sucessos = resultados.stream()
                .filter(r -> r.resposta() != null)
                .count();

        assertEquals(
                1,
                sucessos,
                "Somente uma operação pode ser confirmada"
        );

        validarFalhasConhecidas(resultados);
        validarPersistencia(receita.getId(), receita.getVersion());
    }
}
