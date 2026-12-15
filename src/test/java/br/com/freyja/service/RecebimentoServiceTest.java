
package br.com.freyja.service;

import br.com.freyja.dto.recebimento.RegistrarRecebimentoRequestDTO;
import br.com.freyja.dto.receita.ReceitaResponseDTO;
import br.com.freyja.enums.StatusReceita;
import br.com.freyja.exception.BusinessConflictException;
import br.com.freyja.model.Grupo;
import br.com.freyja.model.Receita;
import br.com.freyja.model.Recebimento;
import br.com.freyja.repository.ReceitaRepository;
import br.com.freyja.repository.RecebimentoRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecebimentoServiceTest {

    private static final Long RECEITA_ID = 1L;
    private static final LocalDate DATA = LocalDate.of(2026, 11, 5);

    @Mock
    private ReceitaRepository receitaRepository;

    @Mock
    private RecebimentoRepository recebimentoRepository;

    @InjectMocks
    private RecebimentoService service;

    private Receita receita;

    @BeforeEach
    void setUp() {
        Grupo grupo = new Grupo();
        grupo.setId(1L);

        receita = new Receita();
        receita.setId(RECEITA_ID);
        receita.setGrupo(grupo);
        receita.setDescricao("Salário");
        receita.setValorPrevisto(new BigDecimal("5000.00"));
        receita.setValorRecebido(BigDecimal.ZERO);
        receita.setStatus(StatusReceita.PENDENTE);
        receita.setCompetencia(LocalDate.of(2026, 11, 1));
        receita.setDataPrevista(DATA);
        receita.setVersion(0L);
    }

    private RegistrarRecebimentoRequestDTO request(String valor) {
        return new RegistrarRecebimentoRequestDTO(
                new BigDecimal(valor),
                DATA
        );
    }

    private void simularReceitaExistente() {
        when(receitaRepository.findById(RECEITA_ID))
                .thenReturn(Optional.of(receita));
    }

    @Test
    void deveRegistrarRecebimentoParcial() {
        simularReceitaExistente();

        when(recebimentoRepository.somarRecebimentosPorReceita(RECEITA_ID))
                .thenReturn(BigDecimal.ZERO);

        when(recebimentoRepository.saveAndFlush(any(Recebimento.class)))
                .thenAnswer(invocation -> {
                    Recebimento r = invocation.getArgument(0);
                    r.setId(10L);
                    return r;
                });

        when(recebimentoRepository
                .findFirstByReceita_IdOrderByDataRecebimentoDescIdDesc(RECEITA_ID))
                .thenAnswer(invocation -> {
                    Recebimento r = new Recebimento();
                    r.setDataRecebimento(DATA);
                    return Optional.of(r);
                });

        when(receitaRepository.saveAndFlush(any(Receita.class)))
                .thenAnswer(invocation -> {
                    Receita r = invocation.getArgument(0);
                    r.setVersion(1L);
                    return r;
                });

        ReceitaResponseDTO resultado = service.registrar(
                RECEITA_ID,
                0L,
                request("2000.00"),
                null
        );

        assertAll(
                () -> assertEquals(StatusReceita.PARCIAL, resultado.status()),
                () -> assertEquals(
                        0,
                        new BigDecimal("2000.00")
                                .compareTo(resultado.valorRecebido())
                ),
                () -> assertEquals(DATA, resultado.dataRecebimento()),
                () -> assertEquals(1L, resultado.version())
        );

        verify(recebimentoRepository)
                .saveAndFlush(any(Recebimento.class));

        verify(receitaRepository)
                .saveAndFlush(receita);
    }

    @Test
    void naoDeveReceberAcimaDoSaldo() {
        simularReceitaExistente();

        when(recebimentoRepository.somarRecebimentosPorReceita(RECEITA_ID))
                .thenReturn(new BigDecimal("4000.00"));

        assertThrows(
                BusinessConflictException.class,
                () -> service.registrar(
                        RECEITA_ID,
                        0L,
                        request("2000.00"),
                        null
                )
        );

        verify(recebimentoRepository, never())
                .saveAndFlush(any(Recebimento.class));

        verify(receitaRepository, never())
                .saveAndFlush(any(Receita.class));
    }

    @Test
    void naoDeveReceberComVersaoDesatualizada() {
        receita.setVersion(2L);
        simularReceitaExistente();

        assertThrows(
                BusinessConflictException.class,
                () -> service.registrar(
                        RECEITA_ID,
                        1L,
                        request("1000.00"),
                        null
                )
        );

        verify(recebimentoRepository, never())
                .saveAndFlush(any(Recebimento.class));

        verify(receitaRepository, never())
                .saveAndFlush(any(Receita.class));
    }
}
