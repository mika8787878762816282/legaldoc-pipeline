package fr.sibony.legaldoc.batch;

import fr.sibony.legaldoc.domain.LegalDocument;
import fr.sibony.legaldoc.enrichment.ContentEnricher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.stereotype.Component;

/**
 * Étape d'enrichissement du chunk.
 *
 * <p>Elle délègue à la stratégie injectée et absorbe ses défaillances. Un
 * enrichissement raté renvoie le document tel quel, non enrichi : il entre
 * dans le corpus et pourra être repris par un job de rattrapage. Faire échouer
 * le lot entier parce qu'un service d'enrichissement est indisponible serait le
 * pire des comportements pour une chaîne d'acquisition.
 */
@Component
public class EnrichmentProcessor implements ItemProcessor<LegalDocument, LegalDocument> {

    private static final Logger log = LoggerFactory.getLogger(EnrichmentProcessor.class);

    private final ContentEnricher enricher;

    public EnrichmentProcessor(ContentEnricher enricher) {
        this.enricher = enricher;
        log.info("Stratégie d'enrichissement active : {}", enricher.name());
    }

    @Override
    public LegalDocument process(LegalDocument document) {
        if (document == null) {
            return null;
        }
        try {
            enricher.enrich(document);
        } catch (RuntimeException e) {
            log.warn("Enrichissement en échec sur {}, document conservé brut : {}",
                    document.getReference(), e.getMessage());
        }
        return document;
    }
}
