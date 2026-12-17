
package br.com.freyja.service;

import br.com.freyja.dto.receitarecorrente.NovaVigenciaValorRequestDTO;
import br.com.freyja.enums.PeriodicidadeReceita;
import br.com.freyja.enums.StatusReceita;
import br.com.freyja.exception.BusinessConflictException;
import br.com.freyja.model.Receita;
import br.com.freyja.model.ReceitaRecorrente;
import br.com.freyja.model.ReceitaRecorrenteValor;
import br.com.freyja.repository.GrupoRepository;
import br.com.freyja.repository.RecebimentoRepository;
import br.com.freyja.repository.ReceitaRepository;
import br.com.freyja.repository.ReceitaRecorrenteRepository;
import br.com.freyja.repository.ReceitaRecorrenteValorRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReceitaRecorrenteServiceTest {

    private static final Long RECORRENTE_ID = 1L;

    @Mock
    private ReceitaRecorrenteRepository recorrenteRepository;

    @Mock
    private ReceitaRecorrenteValorRepository valorRepository;

    @Mock
    private ReceitaRepository receitaRepository;

    @Mock
    private RecebimentoRepository recebimentoRepository;

    @Mock
    private GrupoRepository grupoRepository;

    @InjectMocks
    private ReceitaRecorrenteService service;

    private ReceitaRecorrente recorrente() {
        ReceitaRecorrente r = new ReceitaRecorrente();
        r.setId(RECORRENTE_ID);
        r.setAtiva(true);
        r.setPeriodicidade(PeriodicidadeReceita.MENSAL);
        r.setDataInicio(LocalDate.of(2026, 1, 1));
        return r;
    }

    private Receita receita(
            Long id,
            StatusReceita status,
            boolean personalizada
    ) {
        Receita r = new Receita();
        r.setId(id);
        r.setStatus(status);
        r.setValorPrevisto(new BigDecimal("5000.00"));
        r.setValorRecebido(BigDecimal.ZERO);
        r.setValorPersonalizado(personalizada);
        return r;
    }

    private NovaVigenciaValorRequestDTO request(
            LocalDate competencia
    ) {
        return new NovaVigenciaValorRequestDTO(
                competencia,
                new BigDecimal("5500.00")
        );
    }

    @Test
    void deveAtualizarApenasReceitasElegiveis() {
        LocalDate competencia = YearMonth.now()
                .plusMonths(2)
                .atDay(1);

        Receita normal = receita(
                1L, StatusReceita.PENDENTE, false
        );

        Receita personalizada = receita(
                2L, StatusReceita.PENDENTE, true
        );
        personalizada.setValorPrevisto(
                new BigDecimal("6000.00")
        );

        Receita recebida = receita(
                3L, StatusReceita.RECEBIDA, false
        );
        recebida.setValorRecebido(
                new BigDecimal("5000.00")
        );

        Receita comHistorico = receita(
                4L, StatusReceita.PENDENTE, false
        );

        when(recorrenteRepository.buscarParaGeracao(RECORRENTE_ID))
                .thenReturn(Optional.of(recorrente()));

        ReceitaRecorrenteValor anterior =
                new ReceitaRecorrenteValor();
        anterior.setCompetenciaInicio(
                competencia.minusMonths(1)
        );

        when(valorRepository
                .findFirstByReceitaRecorrente_IdOrderByCompetenciaInicioDesc(
                        RECORRENTE_ID
                ))
                .thenReturn(Optional.of(anterior));

        when(receitaRepository
                .findByReceitaRecorrente_IdAndCompetenciaGreaterThanEqualOrderByCompetenciaAsc(
                        RECORRENTE_ID, competencia
                ))
                .thenReturn(List.of(
                        normal,
                        personalizada,
                        recebida,
                        comHistorico
                ));

        when(recebimentoRepository.existsByReceita_Id(1L))
                .thenReturn(false);

        when(recebimentoRepository.existsByReceita_Id(4L))
                .thenReturn(true);

        var resultado = service.adicionarVigencia(
                RECORRENTE_ID,
                request(competencia)
        );

        assertAll(
                () -> assertEquals(1, resultado.receitasAtualizadas()),
                () -> assertEquals(
                        0,
                        normal.getValorPrevisto()
                                .compareTo(new BigDecimal("5500.00"))
                ),
                () -> assertEquals(
                        0,
                        personalizada.getValorPrevisto()
                                .compareTo(new BigDecimal("6000.00"))
                ),
                () -> assertEquals(
                        0,
                        recebida.getValorPrevisto()
                                .compareTo(new BigDecimal("5000.00"))
                ),
                () -> assertEquals(
                        0,
                        comHistorico.getValorPrevisto()
                                .compareTo(new BigDecimal("5000.00"))
                )
        );

        verify(valorRepository).saveAndFlush(
                any(ReceitaRecorrenteValor.class)
        );
    }

    @Test
    void naoDevePermitirVigenciaDuplicada() {
        LocalDate competencia = YearMonth.now()
                .plusMonths(2)
                .atDay(1);

        ReceitaRecorrenteValor anterior =
                new ReceitaRecorrenteValor();
        anterior.setCompetenciaInicio(competencia);

        when(recorrenteRepository.buscarParaGeracao(RECORRENTE_ID))
                .thenReturn(Optional.of(recorrente()));

        when(valorRepository
                .findFirstByReceitaRecorrente_IdOrderByCompetenciaInicioDesc(
                        RECORRENTE_ID
                ))
                .thenReturn(Optional.of(anterior));

        assertThrows(
                BusinessConflictException.class,
                () -> service.adicionarVigencia(
                        RECORRENTE_ID,
                        request(competencia)
                )
        );

        verify(valorRepository, never())
                .saveAndFlush(any(ReceitaRecorrenteValor.class));
    }
}
