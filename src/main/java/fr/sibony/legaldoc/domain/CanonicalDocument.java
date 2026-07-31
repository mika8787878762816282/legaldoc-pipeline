package fr.sibony.legaldoc.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;

/**
 * Forme pivot produite par la feuille XSLT.
 *
 * <p>Un record : l'objet est immuable, il ne sert qu'à transporter le résultat
 * de la transformation entre deux étapes du chunk. Le mapping vers l'entité JPA
 * est fait explicitement dans {@code CanonicalToEntityProcessor}, ce qui évite
 * de coupler le format d'échange au schéma de base.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JacksonXmlRootElement(localName = "document")
public record CanonicalDocument(
        @JacksonXmlProperty(localName = "reference") String reference,
        @JacksonXmlProperty(localName = "juridiction") String juridiction,
        @JacksonXmlProperty(localName = "date") String date,
        @JacksonXmlProperty(localName = "titre") String titre,
        @JacksonXmlProperty(localName = "texte") String texte
) {
}
