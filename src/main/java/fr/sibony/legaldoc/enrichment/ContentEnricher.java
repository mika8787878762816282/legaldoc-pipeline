package fr.sibony.legaldoc.enrichment;

import fr.sibony.legaldoc.domain.LegalDocument;

/**
 * Contrat d'enrichissement d'un document.
 *
 * <p>L'interface existe pour une raison précise : l'implémentation par défaut
 * est déterministe et locale, une seconde implémentation appelle un modèle de
 * langage. Le job de batch ne connaît que ce contrat, ce qui permet de faire
 * tourner toute la chaîne en intégration continue sans clé d'API et sans réseau,
 * et de basculer sur le modèle par simple configuration.
 */
public interface ContentEnricher {

    /**
     * Enrichit le document sur place : thème, mots-clés, citations, résumé.
     *
     * <p>Une implémentation ne doit jamais lever d'exception pour un contenu
     * inattendu. Un enrichissement partiel vaut mieux qu'un lot en échec.
     */
    void enrich(LegalDocument document);

    /** Nom court, journalisé au démarrage pour savoir quelle stratégie tourne. */
    String name();
}
