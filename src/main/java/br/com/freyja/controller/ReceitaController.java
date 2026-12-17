
package br.com.freyja.controller;

import br.com.freyja.dto.receita.AlterarValorPrevistoRequestDTO;
import br.com.freyja.dto.receita.ReceitaRequestDTO;
import br.com.freyja.dto.receita.ReceitaResponseDTO;
import br.com.freyja.service.ReceitaService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/receitas")
@Validated
public class ReceitaController {

    private final ReceitaService receitaService;

    public ReceitaController(ReceitaService receitaService) {
        this.receitaService = receitaService;
    }

    @PostMapping
    public ResponseEntity<ReceitaResponseDTO> cadastrar(
            @Valid @RequestBody ReceitaRequestDTO request
    ) {
        ReceitaResponseDTO response =
                receitaService.cadastrar(request);

        return ResponseEntity
                .created(URI.create("/receitas/" + response.id()))
                .body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReceitaResponseDTO> buscarPorId(
            @PathVariable @Positive Long id
    ) {
        return ResponseEntity.ok(
                receitaService.buscarPorId(id)
        );
    }

    @GetMapping("/grupo/{grupoId}")
    public ResponseEntity<List<ReceitaResponseDTO>> listar(
            @PathVariable @Positive Long grupoId,
            @RequestParam("mes")
            @DateTimeFormat(pattern = "yyyy-MM")
            YearMonth mes
    ) {
        return ResponseEntity.ok(
                receitaService.listarPorGrupoEMes(grupoId, mes)
        );
    }


    @PatchMapping("/{id}/valor-previsto")
    public ResponseEntity<ReceitaResponseDTO> alterarValorPrevisto(
            @PathVariable @Positive Long id,
            @RequestHeader("If-Match") String ifMatch,
            @Valid @RequestBody
            AlterarValorPrevistoRequestDTO request
    ) {
        Long versao;

        try {
            if (!ifMatch.matches("\"[0-9]+\"")) {
                throw new IllegalArgumentException();
            }

            versao = Long.parseLong(
                    ifMatch.substring(1, ifMatch.length() - 1)
            );
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "If-Match deve conter uma versão válida entre aspas"
            );
        }

        ReceitaResponseDTO response =
                receitaService.alterarValorPrevisto(
                        id,
                        versao,
                        request
                );

        return ResponseEntity.ok()
                .eTag("\"" + response.version() + "\"")
                .body(response);
    }

}
