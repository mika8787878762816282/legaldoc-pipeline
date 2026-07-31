package fr.sibony.legaldoc.enrichment;

import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extrait les articles de code cités dans le corps d'une décision.
 *
 * <p>Volontairement déterministe. Sur ce type d'extraction, une règle explicite
 * est préférable à un modèle : le résultat est reproductible, auditable, et
 * testable sans appel réseau. Le modèle de langage intervient plus loin, sur le
 * résumé et le thème, là où la règle ne sait pas faire.
 */
@Component
public class CitationExtractor {

    /**
     * Reconnaît "article L. 123-4 du code de commerce", "art. R. 45 du code
     * civil", "articles L. 1 et L. 2 du code du travail".
     *
     * <p>Découpage du motif :
     * <ul>
     *   <li>{@code articles?|art\.} le mot déclencheur, au singulier ou au pluriel</li>
     *   <li>{@code ([LRD]\.?\s?[0-9][0-9\-]*)} le numéro, préfixé ou non par la
     *       partie législative, réglementaire ou décret</li>
     *   <li>{@code du (code [^,.;)]+)} le code de rattachement, borné pour ne pas
     *       avaler la fin de la phrase</li>
     * </ul>
     */
    private static final Pattern ARTICLE = Pattern.compile(
            "(?i)\\b(?:articles?|art\\.)\\s+([LRD]\\.?\\s?[0-9][0-9\\-]*)\\s+du\\s+(code\\s+[^,.;)]{3,60})"
    );

    /**
     * Décisions citées : "CE, 12 mars 2024, n° 456789".
     *
     * <p>Le numéro doit se terminer par un chiffre. Sans cette contrainte, la
     * classe {@code [0-9.\-]} avale le point final de la phrase et produit
     * "n° 21-15.402." au lieu de "n° 21-15.402".
     */
    private static final Pattern DECISION = Pattern.compile(
            "(?i)\\b(CE|Cass|CC|CA|TA)\\b[^,]{0,30},\\s*[^,]{4,30},\\s*n[°o]\\s*([0-9](?:[0-9.\\-]*[0-9])?)"
    );

    public Set<String> extract(String texte) {
        Set<String> citations = new LinkedHashSet<>();
        if (texte == null || texte.isBlank()) {
            return citations;
        }

        Matcher articles = ARTICLE.matcher(texte);
        while (articles.find()) {
            String numero = normalizeArticleNumber(articles.group(1));
            String code = normalizeCode(articles.group(2));
            citations.add("article %s du %s".formatted(numero, code));
        }

        Matcher decisions = DECISION.matcher(texte);
        while (decisions.find()) {
            citations.add("%s n° %s".formatted(
                    decisions.group(1).toUpperCase(Locale.FRENCH),
                    decisions.group(2)));
        }

        return citations;
    }

    /** "L 123-4", "l. 123-4" et "L.123-4" désignent le même article. */
    private String normalizeArticleNumber(String raw) {
        String cleaned = raw.trim().replaceAll("\\s+", "").replace(".", "");
        if (cleaned.isEmpty()) {
            return cleaned;
        }
        char prefix = Character.toUpperCase(cleaned.charAt(0));
        return prefix + ". " + cleaned.substring(1);
    }

    private String normalizeCode(String raw) {
        return raw.trim().toLowerCase(Locale.FRENCH).replaceAll("\\s+", " ");
    }
}
