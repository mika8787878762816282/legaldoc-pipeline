package fr.sibony.legaldoc.enrichment;

import fr.sibony.legaldoc.domain.LegalDocument;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.text.BreakIterator;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Enrichissement déterministe, sans appel externe.
 *
 * <p>C'est l'implémentation par défaut. Elle sert en intégration continue, en
 * développement, et de filet de sécurité si le fournisseur de modèle est
 * indisponible. Le classement thématique repose sur un lexique pondéré : simple,
 * explicable, et suffisant pour un premier niveau de tri.
 */
@Component
@ConditionalOnProperty(name = "legaldoc.enricher", havingValue = "rules", matchIfMissing = true)
public class RuleBasedEnricher implements ContentEnricher {

    private static final Map<String, List<String>> LEXIQUE = new LinkedHashMap<>();

    static {
        LEXIQUE.put("Droit fiscal", List.of(
                "impot", "fiscal", "tva", "assiette", "redressement", "contribuable",
                "imposition", "taxe", "plus-value", "abattement"));
        LEXIQUE.put("Droit social", List.of(
                "salarie", "licenciement", "contrat de travail", "prud", "employeur",
                "convention collective", "rupture", "preavis", "anciennete"));
        LEXIQUE.put("Droit des sociétés", List.of(
                "societe", "associe", "gerant", "assemblee generale", "capital",
                "dividende", "statuts", "cession de parts", "actionnaire"));
        LEXIQUE.put("Droit administratif", List.of(
                "administration", "prefet", "recours pour exces de pouvoir", "service public",
                "arrete", "collectivite", "domanialite", "marche public"));
        LEXIQUE.put("Droit civil", List.of(
                "contrat", "responsabilite", "prejudice", "dommages", "obligation",
                "nullite", "bonne foi", "prescription"));
    }

    private final CitationExtractor citationExtractor;

    public RuleBasedEnricher(CitationExtractor citationExtractor) {
        this.citationExtractor = citationExtractor;
    }

    @Override
    public void enrich(LegalDocument document) {
        String texte = document.getTexte() == null ? "" : document.getTexte();
        String normalise = normalize(texte + " " + safe(document.getTitre()));

        document.setTheme(classify(normalise));
        document.setMotsCles(keywords(normalise));
        document.setCitations(citationExtractor.extract(texte));
        document.setResume(summarize(texte));
    }

    @Override
    public String name() {
        return "rules";
    }

    /**
     * Retient le thème dont le lexique marque le plus de points. Un terme
     * composé compte double : "contrat de travail" est bien plus discriminant
     * que "contrat" seul.
     */
    private String classify(String normalise) {
        return LEXIQUE.entrySet().stream()
                .map(e -> Map.entry(e.getKey(), score(normalise, e.getValue())))
                .filter(e -> e.getValue() > 0)
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("Non classé");
    }

    private int score(String normalise, List<String> termes) {
        int total = 0;
        for (String terme : termes) {
            int poids = terme.contains(" ") ? 2 : 1;
            int from = 0;
            int idx;
            while ((idx = normalise.indexOf(terme, from)) >= 0) {
                total += poids;
                from = idx + terme.length();
            }
        }
        return total;
    }

    private Set<String> keywords(String normalise) {
        return LEXIQUE.values().stream()
                .flatMap(List::stream)
                .filter(normalise::contains)
                .limit(12)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * Résumé extractif : les deux premières phrases. Le modèle de langage fait
     * mieux, mais celui-ci ne dépend de rien et ne coûte rien.
     */
    private String summarize(String texte) {
        if (texte == null || texte.isBlank()) {
            return null;
        }
        BreakIterator iterator = BreakIterator.getSentenceInstance(Locale.FRENCH);
        iterator.setText(texte);

        StringBuilder resume = new StringBuilder();
        int start = iterator.first();
        int phrases = 0;
        for (int end = iterator.next(); end != BreakIterator.DONE && phrases < 2; start = end, end = iterator.next()) {
            resume.append(texte, start, end);
            phrases++;
        }
        String result = resume.toString().trim();
        return result.length() > 1000 ? result.substring(0, 997) + "..." : result;
    }

    private String normalize(String s) {
        return s.toLowerCase(Locale.FRENCH)
                .replace('é', 'e').replace('è', 'e').replace('ê', 'e').replace('ë', 'e')
                .replace('à', 'a').replace('â', 'a')
                .replace('î', 'i').replace('ï', 'i')
                .replace('ô', 'o').replace('û', 'u').replace('ù', 'u')
                .replace('ç', 'c');
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }

    /** Exposé pour les tests : la liste des thèmes reconnus. */
    public static List<String> themes() {
        return Arrays.asList(LEXIQUE.keySet().toArray(new String[0]));
    }
}
