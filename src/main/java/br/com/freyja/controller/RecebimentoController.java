
package br.com.freyja.controller;

import br.com.freyja.dto.recebimento.RegistrarRecebimentoRequestDTO;
import br.com.freyja.dto.recebimento.RecebimentoResponseDTO;
import br.com.freyja.dto.receita.ReceitaResponseDTO;
import br.com.freyja.service.RecebimentoIdempotenciaFacade;
import br.com.freyja.service.RecebimentoService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/receitas/{receitaId}/recebimentos")
@Validated
public class RecebimentoController {

    private final RecebimentoIdempotenciaFacade facade;
    private final RecebimentoService recebimentoService;

    public RecebimentoController(
            RecebimentoIdempotenciaFacade facade,
            RecebimentoService recebimentoService
    ) {
        this.facade = facade;
        this.recebimentoService = recebimentoService;
    }

    @PostMapping
    public ResponseEntity<ReceitaResponseDTO> registrar(
            @PathVariable @Positive Long receitaId,
            @RequestHeader("If-Match") String ifMatch,
            @RequestHeader(
                    value = "Idempotency-Key",
                    required = false
            ) String idempotencyKey,
            @Valid @RequestBody
            RegistrarRecebimentoRequestDTO request
    ) {
        Long versao = extrairVersao(ifMatch);

        ReceitaResponseDTO response =
                facade.registrar(
                        receitaId,
                        versao,
                        request,
                        idempotencyKey
                );

        return ResponseEntity.ok()
                .eTag("\"" + response.version() + "\"")
                .body(response);
    }

    @GetMapping
    public ResponseEntity<List<RecebimentoResponseDTO>> listar(
            @PathVariable @Positive Long receitaId
    ) {
        return ResponseEntity.ok(
                recebimentoService.listar(receitaId)
        );
    }

    private Long extrairVersao(String ifMatch) {
        if (ifMatch == null
                || !ifMatch.matches("\"[0-9]+\"")) {
            throw new IllegalArgumentException(
                    "If-Match deve conter uma versão entre aspas"
            );
        }

        try {
            return Long.parseLong(
                    ifMatch.substring(1, ifMatch.length() - 1)
            );
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(
                    "Versão inválida no If-Match"
            );
        }
    }
}
