package fr.sibony.legaldoc.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Document juridique une fois normalisé et enrichi.
 *
 * <p>C'est la forme canonique stockée en base. Les champs issus de
 * l'enrichissement (thème, citations, mots-clés, résumé) sont nullables :
 * un document peut être ingéré avant d'être enrichi, et un enrichissement
 * qui échoue ne doit pas empêcher l'acquisition.
 */
@Entity
@Table(
        name = "legal_document",
        indexes = {
                @Index(name = "idx_legal_document_reference", columnList = "reference", unique = true),
                @Index(name = "idx_legal_document_juridiction", columnList = "juridiction"),
                @Index(name = "idx_legal_document_theme", columnList = "theme")
        }
)
public class LegalDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Référence officielle, sert de clé fonctionnelle et de garde anti-doublon. */
    @Column(nullable = false, length = 160)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private Juridiction juridiction = Juridiction.INCONNUE;

    @Column(name = "date_decision")
    private LocalDate dateDecision;

    @Column(nullable = false, length = 500)
    private String titre;

    @Column(name = "texte", columnDefinition = "text", nullable = false)
    private String texte;

    @Column(length = 60)
    private String theme;

    @Column(name = "resume", length = 1000)
    private String resume;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "legal_document_citation",
            joinColumns = @JoinColumn(name = "document_id")
    )
    @Column(name = "citation", length = 200)
    private Set<String> citations = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "legal_document_keyword",
            joinColumns = @JoinColumn(name = "document_id")
    )
    @Column(name = "keyword", length = 80)
    private Set<String> motsCles = new LinkedHashSet<>();

    @Column(name = "ingested_at", nullable = false)
    private Instant ingestedAt = Instant.now();

    protected LegalDocument() {
        // requis par JPA
    }

    public LegalDocument(String reference, Juridiction juridiction, LocalDate dateDecision,
                         String titre, String texte) {
        this.reference = reference;
        this.juridiction = juridiction == null ? Juridiction.INCONNUE : juridiction;
        this.dateDecision = dateDecision;
        this.titre = titre;
        this.texte = texte;
    }

    public Long getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public Juridiction getJuridiction() {
        return juridiction;
    }

    public LocalDate getDateDecision() {
        return dateDecision;
    }

    public String getTitre() {
        return titre;
    }

    public String getTexte() {
        return texte;
    }

    public String getTheme() {
        return theme;
    }

    public void setTheme(String theme) {
        this.theme = theme;
    }

    public String getResume() {
        return resume;
    }

    public void setResume(String resume) {
        this.resume = resume;
    }

    public Set<String> getCitations() {
        return citations;
    }

    public void setCitations(Set<String> citations) {
        this.citations = citations == null ? new LinkedHashSet<>() : new LinkedHashSet<>(citations);
    }

    public Set<String> getMotsCles() {
        return motsCles;
    }

    public void setMotsCles(Set<String> motsCles) {
        this.motsCles = motsCles == null ? new LinkedHashSet<>() : new LinkedHashSet<>(motsCles);
    }

    public Instant getIngestedAt() {
        return ingestedAt;
    }
}
