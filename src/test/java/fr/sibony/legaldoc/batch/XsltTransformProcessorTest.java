package fr.sibony.legaldoc.batch;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Teste la vraie feuille XSLT, pas une simulation. C'est le seul moyen de
 * détecter une régression dans la transformation, qui est le point le plus
 * fragile de la chaîne puisqu'elle dépend d'un format tiers.
 */
class XsltTransformProcessorTest {

    private XsltTransformProcessor processor;

    @BeforeEach
    void setUp() throws Exception {
        processor = new XsltTransformProcessor(new ClassPathResource("xslt/raw-to-canonical.xsl"));
    }

    private String decision(String formation, String numero, String date, String intitule, String texte) {
        return """
                <decision>
                  <entete>
                    <formation>%s</formation>
                    <numero>%s</numero>
                    <dateDecision>%s</dateDecision>
                  </entete>
                  <intitule>%s</intitule>
                  <contenu>
                    <paragraphe>%s</paragraphe>
                  </contenu>
                </decision>
                """.formatted(formation, numero, date, intitule, texte);
    }

    @Test
    @DisplayName("Construit la référence officielle avec sigle et date française")
    void construitLaReference() throws Exception {
        String out = processor.process(
                decision("Conseil d'Etat", "456789", "2024-03-12", "Un intitulé", "Un paragraphe."));

        assertThat(out).contains("<reference>CE, 12 mars 2024, n° 456789</reference>");
    }

    @Test
    @DisplayName("Reconnaît la Cour de cassation et produit le sigle Cass")
    void sigleCassation() throws Exception {
        String out = processor.process(
                decision("Cour de cassation", "21-15.402", "2023-11-08", "Titre", "Texte."));

        assertThat(out).contains("Cass, 8 novembre 2023, n° 21-15.402");
    }

    @Test
    @DisplayName("Une date illisible ne fait pas échouer la transformation")
    void dateIllisible() throws Exception {
        String out = processor.process(
                decision("Conseil constitutionnel", "2024-1089", "19 septembre 2024", "Titre", "Texte."));

        // La date sort de la référence, le reste du document est produit.
        assertThat(out).contains("<reference>CC, n° 2024-1089</reference>");
        assertThat(out).contains("<titre>Titre</titre>");
    }

    @Test
    @DisplayName("Les paragraphes sont aplatis en un texte continu")
    void aplatitLesParagraphes() throws Exception {
        String raw = """
                <decision>
                  <entete><formation>TA</formation><numero>1</numero><dateDecision>2024-01-01</dateDecision></entete>
                  <intitule>T</intitule>
                  <contenu>
                    <paragraphe>Premier   paragraphe.</paragraphe>
                    <paragraphe>Second paragraphe.</paragraphe>
                  </contenu>
                </decision>
                """;

        String out = processor.process(raw);

        assertThat(out).contains("<texte>Premier paragraphe. Second paragraphe.</texte>");
    }

    @Test
    @DisplayName("Le balisage source non traité ne fuit pas dans le résultat")
    void pasDeFuiteDeBalisage() throws Exception {
        String raw = """
                <decision>
                  <entete><formation>CE</formation><numero>1</numero><dateDecision>2024-01-01</dateDecision></entete>
                  <intitule>T</intitule>
                  <metadonneesInternes>NE DOIT PAS APPARAITRE</metadonneesInternes>
                  <contenu><paragraphe>Texte.</paragraphe></contenu>
                </decision>
                """;

        String out = processor.process(raw);

        assertThat(out).doesNotContain("NE DOIT PAS APPARAITRE");
    }

    @Test
    @DisplayName("Un item vide est filtré plutôt que transformé")
    void itemVide() throws Exception {
        assertThat(processor.process(null)).isNull();
        assertThat(processor.process("   ")).isNull();
    }
}
