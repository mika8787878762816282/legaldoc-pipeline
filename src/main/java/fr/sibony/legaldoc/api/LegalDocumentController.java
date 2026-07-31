package fr.sibony.legaldoc.api;

import fr.sibony.legaldoc.domain.Juridiction;
import fr.sibony.legaldoc.repository.LegalDocumentRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/documents")
@Validated
@Tag(name = "Documents", description = "Consultation du corpus enrichi")
public class LegalDocumentController {

    private final LegalDocumentRepository repository;

    public LegalDocumentController(LegalDocumentRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Recherche paginée, filtrable par juridiction, thème et texte libre")
    public Page<LegalDocumentDto> search(
            @RequestParam(required = false) Juridiction juridiction,
            @RequestParam(required = false) String theme,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {

        var pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "dateDecision").and(Sort.by("id")));

        return repository.search(juridiction, blankToNull(theme), blankToNull(q), pageable)
                .map(LegalDocumentDto::from);
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Document complet, texte intégral inclus")
    public ResponseEntity<LegalDocumentDto.Detail> byId(@PathVariable Long id) {
        return repository.findById(id)
                .map(LegalDocumentDto.Detail::from)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/stats")
    @Transactional(readOnly = true)
    @Operation(summary = "Répartition du corpus par thème et par juridiction")
    public Map<String, Object> stats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", repository.count());
        stats.put("parTheme", toMap(repository.countByTheme()));
        stats.put("parJuridiction", toMap(repository.countByJuridiction()));
        return stats;
    }

    private Map<String, Long> toMap(List<Object[]> rows) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            String cle = switch (row[0]) {
                case null -> "Non renseigné";
                case Juridiction j -> j.libelle();
                default -> row[0].toString();
            };
            result.put(cle, (Long) row[1]);
        }
        return result;
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
