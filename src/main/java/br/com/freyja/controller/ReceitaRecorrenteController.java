
package br.com.freyja.controller;

import br.com.freyja.dto.receitarecorrente.ReceitaRecorrenteRequestDTO;
import br.com.freyja.dto.receitarecorrente.ReceitaRecorrenteResponseDTO;
import br.com.freyja.service.ReceitaRecorrenteService;
import br.com.freyja.dto.receitarecorrente.NovaVigenciaValorRequestDTO;
import br.com.freyja.dto.receitarecorrente.NovaVigenciaValorResponseDTO;
import br.com.freyja.dto.receita.ReceitaResponseDTO;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.YearMonth;
import java.util.List;


import java.net.URI;

@RestController
@RequestMapping("/receitas-recorrentes")
@Validated
public class ReceitaRecorrenteController {

    private final ReceitaRecorrenteService service;

    public ReceitaRecorrenteController(
            ReceitaRecorrenteService service
    ) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ReceitaRecorrenteResponseDTO> cadastrar(
            @Valid @RequestBody ReceitaRecorrenteRequestDTO request
    ) {
        ReceitaRecorrenteResponseDTO response =
                service.cadastrar(request);

        return ResponseEntity
                .created(URI.create(
                        "/receitas-recorrentes/" + response.id()
                ))
                .eTag("\"" + response.version() + "\"")
                .body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReceitaRecorrenteResponseDTO> buscarPorId(
            @PathVariable @Positive Long id
    ) {
        ReceitaRecorrenteResponseDTO response =
                service.buscarPorId(id);

        return ResponseEntity.ok()
                .eTag("\"" + response.version() + "\"")
                .body(response);
    }


    @PostMapping("/{id}/gerar")
    public ResponseEntity<List<ReceitaResponseDTO>> gerarCompetencias(
            @PathVariable @Positive Long id,

            @RequestParam("inicio")
            @DateTimeFormat(pattern = "yyyy-MM")
            YearMonth inicio,

            @RequestParam("fim")
            @DateTimeFormat(pattern = "yyyy-MM")
            YearMonth fim
    ) {
        return ResponseEntity.ok(
                service.gerarCompetencias(id, inicio, fim)
        );
    }


    @PostMapping("/{id}/valores")
    public ResponseEntity<NovaVigenciaValorResponseDTO> adicionarVigencia(
            @PathVariable @Positive Long id,
            @Valid @RequestBody NovaVigenciaValorRequestDTO request
    ) {
        return ResponseEntity.ok(
                service.adicionarVigencia(id, request)
        );
    }


}
