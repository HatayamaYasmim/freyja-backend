
package br.com.freyja.service;

import br.com.freyja.dto.recebimento.RegistrarRecebimentoRequestDTO;
import br.com.freyja.dto.receita.ReceitaResponseDTO;
import br.com.freyja.exception.BusinessConflictException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

@Service
public class RecebimentoIdempotenciaFacade {

    private final RecebimentoService recebimentoService;

    public RecebimentoIdempotenciaFacade(
            RecebimentoService recebimentoService
    ) {
        this.recebimentoService = recebimentoService;
    }

    // Não adicionar @Transactional nesta classe.
    public ReceitaResponseDTO registrar(
            Long receitaId,
            Long versaoEsperada,
            RegistrarRecebimentoRequestDTO request,
            String idempotencyKey
    ) {
        try {
            return recebimentoService.registrar(
                    receitaId,
                    versaoEsperada,
                    request,
                    idempotencyKey
            );

        } catch (
                DataIntegrityViolationException
                | ObjectOptimisticLockingFailureException ex
        ) {
            return recuperarOuLancar(
                    receitaId,
                    request,
                    idempotencyKey,
                    ex
            );

        } catch (BusinessConflictException ex) {
            return recuperarOuLancar(
                    receitaId,
                    request,
                    idempotencyKey,
                    ex
            );
        }
    }

    private ReceitaResponseDTO recuperarOuLancar(
            Long receitaId,
            RegistrarRecebimentoRequestDTO request,
            String idempotencyKey,
            RuntimeException causa
    ) {
        if (idempotencyKey == null) {
            throw causa;
        }

        return recebimentoService
                .recuperarRetryConfirmado(
                        receitaId,
                        request,
                        idempotencyKey
                )
                .orElseThrow(() -> causa);
    }
}
