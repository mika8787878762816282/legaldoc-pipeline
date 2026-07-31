package fr.sibony.legaldoc.repository;

import fr.sibony.legaldoc.domain.Juridiction;
import fr.sibony.legaldoc.domain.LegalDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LegalDocumentRepository extends JpaRepository<LegalDocument, Long> {

    Optional<LegalDocument> findByReference(String reference);

    boolean existsByReference(String reference);

    /**
     * Recherche filtrée. Chaque critère est optionnel : passer {@code null}
     * neutralise la clause correspondante, ce qui évite de multiplier les
     * méthodes dérivées ou de bricoler une Specification pour trois filtres.
     */
    @Query("""
            select d from LegalDocument d
            where (:juridiction is null or d.juridiction = :juridiction)
              and (:theme is null or lower(d.theme) = lower(:theme))
              and (:q is null or lower(d.titre) like lower(concat('%', :q, '%'))
                              or lower(d.texte) like lower(concat('%', :q, '%')))
            """)
    Page<LegalDocument> search(@Param("juridiction") Juridiction juridiction,
                               @Param("theme") String theme,
                               @Param("q") String q,
                               Pageable pageable);

    @Query("select d.theme, count(d) from LegalDocument d group by d.theme order by count(d) desc")
    List<Object[]> countByTheme();

    @Query("select d.juridiction, count(d) from LegalDocument d group by d.juridiction order by count(d) desc")
    List<Object[]> countByJuridiction();
}
