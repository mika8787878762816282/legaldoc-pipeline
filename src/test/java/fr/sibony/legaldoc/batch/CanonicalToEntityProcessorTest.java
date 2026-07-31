package fr.sibony.legaldoc.batch;

import fr.sibony.legaldoc.domain.Juridiction;
import fr.sibony.legaldoc.domain.LegalDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class CanonicalToEntityProcessorTest {

    private final CanonicalToEntityProcessor processor = new CanonicalToEntityProcessor();

    private String canonical(String reference, String juridiction, String date, String titre, String texte) {
        return """
                <document>
                  <reference>%s</reference>
                  <juridiction>%s</juridiction>
                  <date>%s</date>
                  <titre>%s</titre>
                  <texte>%s</texte>
                </document>
                """.formatted(reference, juridiction, date, titre, texte);
    }

    @Test
    @DisplayName("Construit l'entité complète depuis la forme pivot")
    void mappingNominal() throws Exception {
        LegalDocument doc = processor.process(
                canonical("CE, 12 mars 2024, n° 456789", "Conseil d'Etat", "2024-03-12",
                        "Un intitulé", "Le texte de la décision."));

        assertThat(doc).isNotNull();
        assertThat(doc.getReference()).isEqualTo("CE, 12 mars 2024, n° 456789");
        assertThat(doc.getJuridiction()).isEqualTo(Juridiction.CONSEIL_ETAT);
        assertThat(doc.getDateDecision()).isEqualTo(LocalDate.of(2024, 3, 12));
        assertThat(doc.getTexte()).isEqualTo("Le texte de la décision.");
    }

    @Test
    @DisplayName("Une référence absente filtre le document")
    void referenceAbsente() throws Exception {
        assertThat(processor.process(canonical("", "CE", "2024-03-12", "T", "Texte."))).isNull();
    }

    @Test
    @DisplayName("Un texte absent filtre le document")
    void texteAbsent() throws Exception {
        assertThat(processor.process(canonical("REF", "CE", "2024-03-12", "T", ""))).isNull();
    }

    @Test
    @DisplayName("Une date illisible dégrade le champ mais conserve le document")
    void dateIllisible() throws Exception {
        LegalDocument doc = processor.process(
                canonical("REF", "CE", "19 septembre 2024", "T", "Texte."));

        assertThat(doc).isNotNull();
        assertThat(doc.getDateDecision()).isNull();
    }

    @Test
    @DisplayName("Une juridiction inconnue est dégradée en INCONNUE, pas rejetée")
    void juridictionInconnue() throws Exception {
        LegalDocument doc = processor.process(
                canonical("REF", "Tribunal de commerce de Bobigny", "2024-03-12", "T", "Texte."));

        assertThat(doc).isNotNull();
        assertThat(doc.getJuridiction()).isEqualTo(Juridiction.INCONNUE);
    }

    @Test
    @DisplayName("Un intitulé absent reçoit une valeur de repli explicite")
    void titreAbsent() throws Exception {
        LegalDocument doc = processor.process(canonical("REF", "CE", "2024-03-12", "", "Texte."));

        assertThat(doc).isNotNull();
        assertThat(doc.getTitre()).isEqualTo("Sans intitulé");
    }

    @Test
    @DisplayName("Un item vide est filtré")
    void itemVide() throws Exception {
        assertThat(processor.process(null)).isNull();
        assertThat(processor.process("  ")).isNull();
    }
}
