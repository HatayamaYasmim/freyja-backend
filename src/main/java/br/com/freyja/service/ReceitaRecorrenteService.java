
package br.com.freyja.service;

import br.com.freyja.dto.receita.ReceitaResponseDTO;
import br.com.freyja.dto.receitarecorrente.ReceitaRecorrenteRequestDTO;
import br.com.freyja.dto.receitarecorrente.ReceitaRecorrenteResponseDTO;
import br.com.freyja.enums.PeriodicidadeReceita;
import br.com.freyja.enums.StatusReceita;
import br.com.freyja.exception.BusinessConflictException;
import br.com.freyja.exception.ResourceNotFoundException;
import br.com.freyja.model.Grupo;
import br.com.freyja.model.Receita;
import br.com.freyja.model.ReceitaRecorrente;
import br.com.freyja.model.ReceitaRecorrenteValor;
import br.com.freyja.repository.*;
import br.com.freyja.dto.receitarecorrente.NovaVigenciaValorRequestDTO;
import br.com.freyja.dto.receitarecorrente.NovaVigenciaValorResponseDTO;
import br.com.freyja.repository.RecebimentoRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.math.BigDecimal;


@Service
public class ReceitaRecorrenteService {

    private final ReceitaRecorrenteRepository receitaRecorrenteRepository;
    private final ReceitaRecorrenteValorRepository valorRepository;
    private final GrupoRepository grupoRepository;
    private final ReceitaRepository receitaRepository;
    private final RecebimentoRepository recebimentoRepository;

    public ReceitaRecorrenteService(
            ReceitaRecorrenteRepository receitaRecorrenteRepository,
            ReceitaRecorrenteValorRepository valorRepository,
            GrupoRepository grupoRepository,
            ReceitaRepository receitaRepository,
            RecebimentoRepository recebimentoRepository

    ) {
        this.receitaRecorrenteRepository = receitaRecorrenteRepository;
        this.valorRepository = valorRepository;
        this.grupoRepository = grupoRepository;
        this.receitaRepository = receitaRepository;
        this.recebimentoRepository = recebimentoRepository;
    }

    @Transactional
    public ReceitaRecorrenteResponseDTO cadastrar(
            ReceitaRecorrenteRequestDTO request
    ) {
        validarDatas(request.dataInicio(), request.dataFim());

        Grupo grupo = grupoRepository.findById(request.grupoId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Grupo não encontrado: " + request.grupoId()
                ));

        ReceitaRecorrente recorrente = new ReceitaRecorrente();
        recorrente.setGrupo(grupo);
        recorrente.setDescricao(request.descricao().trim());
        recorrente.setPeriodicidade(request.periodicidade());
        recorrente.setDiaRecebimento(request.diaRecebimento());
        recorrente.setDataInicio(request.dataInicio());
        recorrente.setDataFim(request.dataFim());
        recorrente.setAtiva(true);

        ReceitaRecorrente salva =
                receitaRecorrenteRepository.saveAndFlush(recorrente);

        ReceitaRecorrenteValor valorInicial =
                new ReceitaRecorrenteValor();

        valorInicial.setReceitaRecorrente(salva);
        valorInicial.setCompetenciaInicio(
                request.dataInicio().withDayOfMonth(1)
        );
        valorInicial.setValor(request.valorInicial());

        valorRepository.saveAndFlush(valorInicial);

        return ReceitaRecorrenteResponseDTO.fromEntity(
                salva,
                valorInicial.getValor()
        );
    }

    @Transactional(readOnly = true)
    public ReceitaRecorrenteResponseDTO buscarPorId(Long id) {
        ReceitaRecorrente recorrente =
                receitaRecorrenteRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Receita recorrente não encontrada: " + id
                        ));

        LocalDate competencia =
                LocalDate.now().withDayOfMonth(1);

        var valor = valorRepository
                .findFirstByReceitaRecorrente_IdAndCompetenciaInicioLessThanEqualOrderByCompetenciaInicioDesc(
                        id,
                        competencia
                )
                .orElseGet(() -> valorRepository
                        .findFirstByReceitaRecorrente_IdAndCompetenciaInicioLessThanEqualOrderByCompetenciaInicioDesc(
                                id,
                                recorrente.getDataInicio().withDayOfMonth(1)
                        )
                        .orElseThrow());

        return ReceitaRecorrenteResponseDTO.fromEntity(
                recorrente,
                valor.getValor()
        );
    }

    private void validarDatas(
            LocalDate dataInicio,
            LocalDate dataFim
    ) {
        if (dataInicio == null) {
            throw new IllegalArgumentException(
                    "A data de início é obrigatória"
            );
        }

        if (dataFim != null && dataFim.isBefore(dataInicio)) {
            throw new IllegalArgumentException(
                    "A data final não pode ser anterior ao início"
            );
        }
    }


    @Transactional
    public List<ReceitaResponseDTO> gerarCompetencias(
            Long recorrenteId,
            YearMonth inicio,
            YearMonth fim
    ) {
        validarPeriodo(inicio, fim);

        ReceitaRecorrente recorrente = receitaRecorrenteRepository
                .buscarParaGeracao(recorrenteId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Receita recorrente não encontrada: " + recorrenteId
                ));

        if (!Boolean.TRUE.equals(recorrente.getAtiva())) {
            throw new BusinessConflictException(
                    "Não é possível gerar receitas de uma recorrência inativa"
            );
        }

        List<ReceitaResponseDTO> resultado = new ArrayList<>();

        YearMonth competencia = inicio;

        while (!competencia.isAfter(fim)) {
            LocalDate primeiroDia = competencia.atDay(1);

            if (deveGerar(recorrente, competencia)) {
                var existente = receitaRepository
                        .findByReceitaRecorrente_IdAndCompetencia(
                                recorrenteId,
                                primeiroDia
                        );

                Receita receita;

                if (existente.isPresent()) {
                    // Preservar qualquer edição ou recebimento anterior.
                    receita = existente.get();
                } else {
                    var valor = valorRepository
                            .findFirstByReceitaRecorrente_IdAndCompetenciaInicioLessThanEqualOrderByCompetenciaInicioDesc(
                                    recorrenteId,
                                    primeiroDia
                            )
                            .orElseThrow(() -> new IllegalStateException(
                                    "Valor não encontrado para a competência "
                                            + primeiroDia
                            ));

                    LocalDate dataPrevista = competencia.atDay(
                            Math.min(
                                    recorrente.getDiaRecebimento(),
                                    competencia.lengthOfMonth()
                            )
                    );

                    receita = new Receita();
                    receita.setGrupo(recorrente.getGrupo());
                    receita.setReceitaRecorrente(recorrente);
                    receita.setDescricao(recorrente.getDescricao());
                    receita.setValorPrevisto(valor.getValor());
                    receita.setValorRecebido(java.math.BigDecimal.ZERO);
                    receita.setCompetencia(primeiroDia);
                    receita.setDataPrevista(dataPrevista);
                    receita.setStatus(StatusReceita.PENDENTE);

                    receita = receitaRepository.save(receita);
                }

                resultado.add(ReceitaResponseDTO.fromEntity(receita));
            }

            competencia = competencia.plusMonths(1);
        }

        receitaRepository.flush();

        return resultado;
    }

    private boolean deveGerar(
            ReceitaRecorrente recorrente,
            YearMonth competencia
    ) {
        LocalDate inicio = recorrente.getDataInicio();

        if (competencia.isBefore(YearMonth.from(inicio))) {
            return false;
        }

        if (recorrente.getPeriodicidade() == PeriodicidadeReceita.ANUAL
                && competencia.getMonthValue() != inicio.getMonthValue()) {
            return false;
        }

        LocalDate dataPrevista = competencia.atDay(
                Math.min(
                        recorrente.getDiaRecebimento(),
                        competencia.lengthOfMonth()
                )
        );

        if (dataPrevista.isBefore(inicio)) {
            return false;
        }

        LocalDate fim = recorrente.getDataFim();

        return fim == null || !dataPrevista.isAfter(fim);
    }

    private void validarPeriodo(YearMonth inicio, YearMonth fim) {
        if (inicio == null || fim == null) {
            throw new IllegalArgumentException(
                    "Informe as competências inicial e final"
            );
        }

        if (inicio.isAfter(fim)) {
            throw new IllegalArgumentException(
                    "A competência inicial deve ser anterior ou igual à final"
            );
        }

        long quantidadeMeses = java.time.temporal.ChronoUnit.MONTHS
                .between(inicio, fim) + 1;

        if (quantidadeMeses > 24) {
            throw new IllegalArgumentException(
                    "É permitido gerar no máximo 24 meses por requisição"
            );
        }
    }


    @Transactional
    public NovaVigenciaValorResponseDTO adicionarVigencia(
            Long recorrenteId,
            NovaVigenciaValorRequestDTO request
    ) {
        if (request == null
                || request.competenciaInicio() == null
                || request.valor() == null
                || request.valor().signum() <= 0
                || request.valor().scale() > 2
                || request.valor().precision()
                - request.valor().scale() > 13) {
            throw new IllegalArgumentException(
                    "Informe uma competência e um valor válido"
            );
        }

        LocalDate competenciaInicio = request.competenciaInicio();

        if (competenciaInicio.getDayOfMonth() != 1) {
            throw new IllegalArgumentException(
                    "A competência deve ser o primeiro dia do mês"
            );
        }

        if (competenciaInicio.isBefore(
                LocalDate.now().withDayOfMonth(1))) {
            throw new BusinessConflictException(
                    "A vigência deve começar no mês atual ou em um mês futuro"
            );
        }

        // O bloqueio serializa alterações na mesma recorrência.
        ReceitaRecorrente recorrente = receitaRecorrenteRepository
                .buscarParaGeracao(recorrenteId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Receita recorrente não encontrada: " + recorrenteId
                ));

        if (!Boolean.TRUE.equals(recorrente.getAtiva())) {
            throw new BusinessConflictException(
                    "A recorrência está inativa"
            );
        }

        if (YearMonth.from(competenciaInicio).isBefore(
                YearMonth.from(recorrente.getDataInicio()))) {
            throw new BusinessConflictException(
                    "A vigência não pode começar antes da recorrência"
            );
        }

        if (recorrente.getDataFim() != null
                && competenciaInicio.isAfter(recorrente.getDataFim())) {
            throw new BusinessConflictException(
                    "A vigência está fora do período da recorrência"
            );
        }

        if (recorrente.getPeriodicidade()
                == PeriodicidadeReceita.ANUAL
                && competenciaInicio.getMonthValue()
                != recorrente.getDataInicio().getMonthValue()) {
            throw new BusinessConflictException(
                    "A vigência anual deve começar no mês da recorrência"
            );
        }

        var ultimaVigencia = valorRepository
                .findFirstByReceitaRecorrente_IdOrderByCompetenciaInicioDesc(
                        recorrenteId
                )
                .orElseThrow(() -> new IllegalStateException(
                        "A recorrência não possui valor inicial"
                ));

        if (!competenciaInicio.isAfter(
                ultimaVigencia.getCompetenciaInicio())) {
            throw new BusinessConflictException(
                    "A nova vigência deve ser posterior à última cadastrada"
            );
        }

        ReceitaRecorrenteValor novoValor =
                new ReceitaRecorrenteValor();

        novoValor.setReceitaRecorrente(recorrente);
        novoValor.setCompetenciaInicio(competenciaInicio);
        novoValor.setValor(request.valor());

        valorRepository.saveAndFlush(novoValor);

        var receitas = receitaRepository
                .findByReceitaRecorrente_IdAndCompetenciaGreaterThanEqualOrderByCompetenciaAsc(
                        recorrenteId,
                        competenciaInicio
                );

        int atualizadas = 0;

        for (Receita receita : receitas) {

            // Uma edição pontual sempre prevalece.
            if (Boolean.TRUE.equals(
                    receita.getValorPersonalizado())) {
                continue;
            }

            // Não alterar receitas já recebidas ou canceladas.
            if (receita.getStatus() != StatusReceita.PENDENTE
                    || receita.getValorRecebido().signum() != 0
                    || recebimentoRepository.existsByReceita_Id(
                    receita.getId())) {
                continue;
            }

            if (receita.getValorPrevisto()
                    .compareTo(request.valor()) == 0) {
                continue;
            }

            receita.setValorPrevisto(request.valor());
            atualizadas++;
        }

        receitaRepository.saveAllAndFlush(receitas);

        return new NovaVigenciaValorResponseDTO(
                recorrenteId,
                competenciaInicio,
                request.valor(),
                atualizadas
        );
    }


}
