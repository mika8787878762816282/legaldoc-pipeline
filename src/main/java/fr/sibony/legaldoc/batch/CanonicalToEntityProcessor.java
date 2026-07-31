package fr.sibony.legaldoc.batch;

import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import fr.sibony.legaldoc.domain.CanonicalDocument;
import fr.sibony.legaldoc.domain.Juridiction;
import fr.sibony.legaldoc.domain.LegalDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Désérialise la forme pivot et construit l'entité persistée.
 *
 * <p>La règle de tolérance est explicite : une référence ou un texte manquant
 * rend le document inexploitable, il est filtré. Une date ou une juridiction
 * illisible est dégradée, le document reste dans le corpus. Cette asymétrie
 * évite de perdre du contenu pour un défaut de métadonnée.
 */
@Component
public class CanonicalToEntityProcessor implements ItemProcessor<String, LegalDocument> {

    private static final Logger log = LoggerFactory.getLogger(CanonicalToEntityProcessor.class);

    private final XmlMapper xmlMapper = new XmlMapper();

    @Override
    public LegalDocument process(String canonicalXml) throws Exception {
        if (canonicalXml == null || canonicalXml.isBlank()) {
            return null;
        }

        CanonicalDocument canonical = xmlMapper.readValue(canonicalXml, CanonicalDocument.class);

        if (isBlank(canonical.reference()) || isBlank(canonical.texte())) {
            log.warn("Document écarté, référence ou texte absent : {}", abbreviate(canonicalXml));
            return null; // filtré, comptabilisé par Spring Batch en filterCount
        }

        return new LegalDocument(
                canonical.reference().trim(),
                Juridiction.fromLibelle(canonical.juridiction()),
                parseDate(canonical.date(), canonical.reference()),
                isBlank(canonical.titre()) ? "Sans intitulé" : canonical.titre().trim(),
                canonical.texte().trim()
        );
    }

    private LocalDate parseDate(String raw, String reference) {
        if (isBlank(raw)) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            log.warn("Date illisible « {} » sur {}, document conservé sans date", raw, reference);
            return null;
        }
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private String abbreviate(String s) {
        return s.length() <= 120 ? s : s.substring(0, 120) + "...";
    }
}
