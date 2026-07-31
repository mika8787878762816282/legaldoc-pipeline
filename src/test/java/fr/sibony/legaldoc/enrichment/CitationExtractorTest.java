package fr.sibony.legaldoc.enrichment;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CitationExtractorTest {

    private final CitationExtractor extractor = new CitationExtractor();

    @ParameterizedTest(name = "« {0} » donne « {1} »")
    @CsvSource(delimiter = '|', value = {
            "Vu l'article L. 121-1 du code des relations entre le public et l'administration.|article L. 121-1 du code des relations entre le public et l'administration",
            "Aux termes de l'article L.1235-1 du code du travail|article L. 1235-1 du code du travail",
            "art. R 45 du code civil|article R. 45 du code civil",
            "les articles L 123-4 du code de commerce|article L. 123-4 du code de commerce"
    })
    @DisplayName("Reconnaît les articles quelle que soit la ponctuation du numéro")
    void extraitLesArticles(String texte, String attendu) {
        assertThat(extractor.extract(texte)).contains(attendu);
    }

    @Test
    @DisplayName("Normalise deux écritures du même article vers une seule entrée")
    void dedupliqueLesVariantesDEcriture() {
        String texte = "l'article L.123-4 du code de commerce, puis l'article L 123-4 du code de commerce";

        Set<String> citations = extractor.extract(texte);

        assertThat(citations).containsExactly("article L. 123-4 du code de commerce");
    }

    @Test
    @DisplayName("Extrait les décisions citées")
    void extraitLesDecisions() {
        String texte = "Dans le même sens, CE, 12 mars 2024, n° 456789 et Cass, 8 novembre 2023, n° 21-15.402.";

        assertThat(extractor.extract(texte))
                .contains("CE n° 456789", "CASS n° 21-15.402");
    }

    @Test
    @DisplayName("N'invente rien sur un texte sans citation")
    void aucuneCitation() {
        assertThat(extractor.extract("Le requérant demande l'annulation de la décision.")).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\n"})
    @DisplayName("Absorbe les entrées vides sans exception")
    void entreesVides(String texte) {
        assertThat(extractor.extract(texte)).isEmpty();
    }

    @Test
    @DisplayName("Le nom du code ne déborde pas sur la suite de la phrase")
    void borneLeNomDuCode() {
        String texte = "l'article L. 57 du livre des procédures fiscales, la proposition doit être motivée.";

        Set<String> citations = extractor.extract(texte);

        // "livre des procédures fiscales" ne commence pas par "code" : pas de faux positif
        assertThat(citations).noneMatch(c -> c.contains("la proposition"));
    }
}
