package fr.sibony.legaldoc.domain;

import java.util.Arrays;

/**
 * Juridictions couvertes par le corpus.
 *
 * <p>Le code source XML fournit un libellé libre ("Conseil d'Etat", "CE",
 * "conseil d etat"). La normalisation vers cet enum fait partie de l'étape
 * d'acquisition : un référentiel fermé est indispensable pour pouvoir filtrer
 * et agréger ensuite.
 */
public enum Juridiction {

    CONSEIL_ETAT("Conseil d'État", "CE", "conseil d etat", "conseil d'etat"),
    COUR_CASSATION("Cour de cassation", "Cass", "cour de cassation", "cass civ", "cass com", "cass soc"),
    CONSEIL_CONSTITUTIONNEL("Conseil constitutionnel", "CC", "conseil constitutionnel"),
    COUR_APPEL("Cour d'appel", "CA", "cour d appel", "cour d'appel"),
    TRIBUNAL_ADMINISTRATIF("Tribunal administratif", "TA", "tribunal administratif"),
    INCONNUE("Juridiction non identifiée");

    private final String libelle;
    private final String[] alias;

    Juridiction(String libelle, String... alias) {
        this.libelle = libelle;
        this.alias = alias;
    }

    public String libelle() {
        return libelle;
    }

    /**
     * Normalise un libellé libre. Ne lève jamais d'exception : un document dont
     * la juridiction est illisible doit entrer dans le corpus marqué INCONNUE
     * plutôt que faire échouer tout le lot.
     */
    public static Juridiction fromLibelle(String raw) {
        if (raw == null || raw.isBlank()) {
            return INCONNUE;
        }
        String needle = normalize(raw);
        return Arrays.stream(values())
                .filter(j -> j != INCONNUE)
                .filter(j -> matches(j, needle))
                .findFirst()
                .orElse(INCONNUE);
    }

    private static boolean matches(Juridiction j, String needle) {
        if (normalize(j.libelle).equals(needle)) {
            return true;
        }
        return Arrays.stream(j.alias).anyMatch(a -> normalize(a).equals(needle));
    }

    private static String normalize(String s) {
        return s.trim().toLowerCase()
                .replace('é', 'e').replace('è', 'e').replace('ê', 'e')
                .replace('à', 'a').replace('ç', 'c')
                .replaceAll("[^a-z ]", "")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
