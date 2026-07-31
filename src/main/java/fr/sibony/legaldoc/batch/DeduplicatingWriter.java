package fr.sibony.legaldoc.batch;

import fr.sibony.legaldoc.domain.LegalDocument;
import fr.sibony.legaldoc.repository.LegalDocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.item.Chunk;
import org.springframework.batch.item.ItemWriter;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Écrit le chunk en écartant les doublons.
 *
 * <p>Deux niveaux de déduplication, parce que les deux cas se produisent :
 * <ul>
 *   <li><b>dans le chunk</b> : le même arrêt apparaît deux fois dans un export,
 *       cas fréquent quand le fournisseur concatène plusieurs livraisons ;</li>
 *   <li><b>en base</b> : le job est rejoué sur un corpus déjà partiellement
 *       ingéré, ce qui doit rester sans effet.</li>
 * </ul>
 *
 * <p>La contrainte d'unicité en base reste la garde ultime. Ce writer évite
 * simplement de la faire sauter à chaque relance, ce qui rend le job idempotent
 * et rejouable sans nettoyage préalable.
 */
@Component
public class DeduplicatingWriter implements ItemWriter<LegalDocument> {

    private static final Logger log = LoggerFactory.getLogger(DeduplicatingWriter.class);

    private final LegalDocumentRepository repository;

    public DeduplicatingWriter(LegalDocumentRepository repository) {
        this.repository = repository;
    }

    @Override
    public void write(Chunk<? extends LegalDocument> chunk) {
        List<LegalDocument> aEcrire = new ArrayList<>(chunk.size());
        Set<String> vuesDansCeChunk = new HashSet<>();
        int ignores = 0;

        for (LegalDocument document : chunk) {
            String reference = document.getReference();
            if (!vuesDansCeChunk.add(reference) || repository.existsByReference(reference)) {
                ignores++;
                continue;
            }
            aEcrire.add(document);
        }

        if (ignores > 0) {
            log.info("{} doublon(s) ignoré(s) sur un chunk de {}", ignores, chunk.size());
        }
        if (!aEcrire.isEmpty()) {
            repository.saveAll(aEcrire);
        }
    }
}
