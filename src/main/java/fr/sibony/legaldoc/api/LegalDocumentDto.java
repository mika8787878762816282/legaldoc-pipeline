package fr.sibony.legaldoc.api;

import fr.sibony.legaldoc.domain.LegalDocument;

import java.time.LocalDate;
import java.util.List;

/**
 * Vue exposée par l'API.
 *
 * <p>Un DTO plutôt que l'entité directement : l'entité porte des collections en
 * chargement paresseux et une identité technique, la sérialiser telle quelle
 * expose le schéma de base et ouvre la porte aux LazyInitializationException.
 */
public record LegalDocumentDto(
        Long id,
        String reference,
        String juridiction,
        LocalDate dateDecision,
        String titre,
        String theme,
        String resume,
        List<String> citations,
        List<String> motsCles
) {

    public static LegalDocumentDto from(LegalDocument d) {
        return new LegalDocumentDto(
                d.getId(),
                d.getReference(),
                d.getJuridiction().libelle(),
                d.getDateDecision(),
                d.getTitre(),
                d.getTheme(),
                d.getResume(),
                List.copyOf(d.getCitations()),
                List.copyOf(d.getMotsCles())
        );
    }

    /** Variante détaillée, texte intégral inclus. */
    public record Detail(LegalDocumentDto entete, String texte) {
        public static Detail from(LegalDocument d) {
            return new Detail(LegalDocumentDto.from(d), d.getTexte());
        }
    }
}
