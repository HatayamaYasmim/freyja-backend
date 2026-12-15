
package br.com.freyja.service;

import br.com.freyja.dto.recebimento.RegistrarRecebimentoRequestDTO;
import br.com.freyja.dto.recebimento.RecebimentoResponseDTO;
import br.com.freyja.dto.receita.ReceitaResponseDTO;
import br.com.freyja.enums.StatusReceita;
import br.com.freyja.exception.BusinessConflictException;
import br.com.freyja.exception.ResourceNotFoundException;
import br.com.freyja.model.Recebimento;
import br.com.freyja.model.Receita;
import br.com.freyja.repository.RecebimentoRepository;
import br.com.freyja.repository.ReceitaRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class RecebimentoService {

    private final ReceitaRepository receitaRepository;
    private final RecebimentoRepository recebimentoRepository;

    public RecebimentoService(
            ReceitaRepository receitaRepository,
            RecebimentoRepository recebimentoRepository
    ) {
        this.receitaRepository = receitaRepository;
        this.recebimentoRepository = recebimentoRepository;
    }

    @Transactional
    public ReceitaResponseDTO registrar(
            Long receitaId,
            Long versaoEsperada,
            RegistrarRecebimentoRequestDTO request,
            String idempotencyKey
    ) {
        validarRequest(request);

        String chave = validarChave(idempotencyKey);

        // Verificar retry antes da versão da receita.
        if (chave != null) {
            Optional<Recebimento> existente =
                    recebimentoRepository.findByIdempotencyKey(chave);

            if (existente.isPresent()) {
                Recebimento recebimento = existente.get();

                boolean mesmosDados =
                        Objects.equals(
                                recebimento.getReceita().getId(),
                                receitaId
                        )
                                && recebimento.getValor()
                                .compareTo(request.valor()) == 0
                                && Objects.equals(
                                recebimento.getDataRecebimento(),
                                request.dataRecebimento()
                        );

                if (!mesmosDados) {
                    throw new BusinessConflictException(
                            "Chave de idempotência utilizada com dados diferentes"
                    );
                }

                // Retry confirmado: não registrar novamente.
                return ReceitaResponseDTO.fromEntity(
                        buscarReceita(receitaId)
                );
            }
        }

        Receita receita = buscarReceita(receitaId);
        validarVersao(receita, versaoEsperada);

        if (receita.getStatus() != StatusReceita.PENDENTE
                && receita.getStatus() != StatusReceita.PARCIAL) {
            throw new BusinessConflictException(
                    "A receita não permite novos recebimentos"
            );
        }

        BigDecimal totalAnterior =
                recebimentoRepository.somarRecebimentosPorReceita(
                        receitaId
                );

        BigDecimal saldo = receita.getValorPrevisto()
                .subtract(totalAnterior);

        if (request.valor().compareTo(saldo) > 0) {
            throw new BusinessConflictException(
                    "O recebimento ultrapassa o saldo previsto"
            );
        }

        Recebimento recebimento = new Recebimento();
        recebimento.setReceita(receita);
        recebimento.setValor(request.valor());
        recebimento.setDataRecebimento(request.dataRecebimento());
        recebimento.setIdempotencyKey(chave);

        recebimentoRepository.saveAndFlush(recebimento);

        // Calcular antes de alterar a entidade Receita.
        BigDecimal totalAtual =
                totalAnterior.add(request.valor());

        LocalDate ultimaData = recebimentoRepository
                .findFirstByReceita_IdOrderByDataRecebimentoDescIdDesc(
                        receitaId
                )
                .map(Recebimento::getDataRecebimento)
                .orElseThrow();

        receita.setValorRecebido(totalAtual);
        receita.setDataRecebimento(ultimaData);

        receita.setStatus(
                totalAtual.compareTo(receita.getValorPrevisto()) == 0
                        ? StatusReceita.RECEBIDA
                        : StatusReceita.PARCIAL
        );

        Receita salva = receitaRepository.saveAndFlush(receita);

        return ReceitaResponseDTO.fromEntity(salva);
    }

    @Transactional(readOnly = true)
    public List<RecebimentoResponseDTO> listar(Long receitaId) {
        buscarReceita(receitaId);

        return recebimentoRepository
                .findByReceita_IdOrderByDataRecebimentoAscIdAsc(
                        receitaId
                )
                .stream()
                .map(RecebimentoResponseDTO::fromEntity)
                .toList();
    }

    private Receita buscarReceita(Long id) {
        return receitaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Receita não encontrada: " + id
                ));
    }

    private void validarRequest(
            RegistrarRecebimentoRequestDTO request
    ) {
        if (request == null
                || request.valor() == null
                || request.valor().signum() <= 0
                || request.valor().scale() > 2
                || request.valor().precision()
                - request.valor().scale() > 13
                || request.dataRecebimento() == null) {
            throw new IllegalArgumentException(
                    "Informe valor positivo com até duas casas decimais e a data"
            );
        }
    }

    private void validarVersao(
            Receita receita,
            Long versaoEsperada
    ) {
        if (versaoEsperada == null || versaoEsperada < 0) {
            throw new IllegalArgumentException(
                    "Versão inválida"
            );
        }

        if (!Objects.equals(
                receita.getVersion(),
                versaoEsperada
        )) {
            throw new BusinessConflictException(
                    "A receita foi alterada. Atualize os dados."
            );
        }
    }

    private String validarChave(String chave) {
        if (chave == null) {
            return null;
        }

        try {
            UUID uuid = UUID.fromString(chave);

            // Exigir representação canônica da chave.
            if (!uuid.toString().equalsIgnoreCase(chave)) {
                throw new IllegalArgumentException();
            }

            return uuid.toString();
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "Idempotency-Key deve ser um UUID válido"
            );
        }
    }


    @Transactional(readOnly = true)
    public Optional<ReceitaResponseDTO> recuperarRetryConfirmado(
            Long receitaId,
            RegistrarRecebimentoRequestDTO request,
            String idempotencyKey
    ) {
        validarRequest(request);

        String chave = validarChave(idempotencyKey);

        if (chave == null) {
            return Optional.empty();
        }

        Optional<Recebimento> existente =
                recebimentoRepository.findByIdempotencyKey(chave);

        if (existente.isEmpty()) {
            return Optional.empty();
        }

        Recebimento recebimento = existente.get();

        boolean mesmosDados =
                Objects.equals(
                        recebimento.getReceita().getId(),
                        receitaId
                )
                        && recebimento.getValor()
                        .compareTo(request.valor()) == 0
                        && Objects.equals(
                        recebimento.getDataRecebimento(),
                        request.dataRecebimento()
                );

        if (!mesmosDados) {
            throw new BusinessConflictException(
                    "Chave de idempotência utilizada com dados diferentes"
            );
        }

        Receita receita = buscarReceita(receitaId);

        return Optional.of(
                ReceitaResponseDTO.fromEntity(receita)
        );
    }

}
