package fr.sibony.legaldoc.enrichment;

import fr.sibony.legaldoc.domain.Juridiction;
import fr.sibony.legaldoc.domain.LegalDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class RuleBasedEnricherTest {

    @Mock
    private CitationExtractor citationExtractor;

    @InjectMocks
    private RuleBasedEnricher enricher;

    private LegalDocument document(String titre, String texte) {
        return new LegalDocument("REF-1", Juridiction.CONSEIL_ETAT, LocalDate.of(2024, 3, 12), titre, texte);
    }

    @Test
    @DisplayName("Classe une décision prud'homale en droit social")
    void classeEnDroitSocial() {
        given(citationExtractor.extract(anyString())).willReturn(Set.of());
        LegalDocument doc = document(
                "Licenciement sans cause réelle et sérieuse",
                "Le salarié conteste son licenciement. L'employeur doit rapporter la preuve du motif. "
                        + "Le contrat de travail prévoyait un préavis.");

        enricher.enrich(doc);

        assertThat(doc.getTheme()).isEqualTo("Droit social");
    }

    @Test
    @DisplayName("Classe un redressement en droit fiscal")
    void classeEnDroitFiscal() {
        given(citationExtractor.extract(anyString())).willReturn(Set.of());
        LegalDocument doc = document(
                "Redressement et procédure contradictoire",
                "La société conteste le redressement au titre de l'impôt sur les sociétés et de la TVA. "
                        + "Le contribuable doit pouvoir formuler ses observations sur l'imposition.");

        enricher.enrich(doc);

        assertThat(doc.getTheme()).isEqualTo("Droit fiscal");
    }

    @Test
    @DisplayName("Les termes composés pèsent plus lourd que les termes isolés")
    void termeComposePrioritaire() {
        given(citationExtractor.extract(anyString())).willReturn(Set.of());
        // "contrat" seul tire vers le droit civil, "contrat de travail" doit
        // emporter la décision vers le droit social.
        LegalDocument doc = document(
                "Rupture",
                "Le contrat de travail liant les parties. Le contrat de travail a été rompu. Un contrat.");

        enricher.enrich(doc);

        assertThat(doc.getTheme()).isEqualTo("Droit social");
    }

    @Test
    @DisplayName("Un texte hors lexique n'est pas classé de force")
    void nonClasse() {
        given(citationExtractor.extract(anyString())).willReturn(Set.of());
        LegalDocument doc = document("Titre neutre", "Aucun terme du lexique ici, juste une phrase.");

        enricher.enrich(doc);

        assertThat(doc.getTheme()).isEqualTo("Non classé");
    }

    @Test
    @DisplayName("Délègue l'extraction des citations et reprend le résultat")
    void delegueLesCitations() {
        Set<String> attendues = Set.of("article L. 1235-1 du code du travail");
        given(citationExtractor.extract(anyString())).willReturn(attendues);
        LegalDocument doc = document("Titre", "Vu l'article L. 1235-1 du code du travail.");

        enricher.enrich(doc);

        verify(citationExtractor).extract(doc.getTexte());
        assertThat(doc.getCitations()).containsExactlyElementsOf(attendues);
    }

    @Test
    @DisplayName("Le résumé reprend les deux premières phrases")
    void resumeExtractif() {
        given(citationExtractor.extract(anyString())).willReturn(Set.of());
        LegalDocument doc = document("Titre",
                "Première phrase du texte. Deuxième phrase du texte. Troisième phrase à exclure.");

        enricher.enrich(doc);

        assertThat(doc.getResume())
                .contains("Première phrase du texte.")
                .contains("Deuxième phrase du texte.")
                .doesNotContain("Troisième phrase");
    }

    @Test
    @DisplayName("Un texte vide ne produit pas de résumé et ne lève rien")
    void texteVide() {
        given(citationExtractor.extract(anyString())).willReturn(Set.of());
        LegalDocument doc = document("Titre", "");

        enricher.enrich(doc);

        assertThat(doc.getResume()).isNull();
        assertThat(doc.getTheme()).isEqualTo("Non classé");
    }
}
