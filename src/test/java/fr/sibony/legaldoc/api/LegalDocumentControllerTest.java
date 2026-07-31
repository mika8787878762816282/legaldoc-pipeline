package fr.sibony.legaldoc.api;

import fr.sibony.legaldoc.domain.Juridiction;
import fr.sibony.legaldoc.domain.LegalDocument;
import fr.sibony.legaldoc.repository.LegalDocumentRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test de la couche web isolée. Le repository est simulé : on vérifie le
 * contrat HTTP, la sérialisation et la gestion d'erreur, pas la persistance,
 * qui est couverte par le test d'intégration du job.
 */
@WebMvcTest(LegalDocumentController.class)
class LegalDocumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LegalDocumentRepository repository;

    private LegalDocument document() {
        LegalDocument d = new LegalDocument(
                "CE, 12 mars 2024, n° 456789",
                Juridiction.CONSEIL_ETAT,
                LocalDate.of(2024, 3, 12),
                "Recours pour excès de pouvoir",
                "Le texte intégral de la décision.");
        d.setTheme("Droit administratif");
        d.setResume("Un résumé.");
        d.setCitations(Set.of("article L. 121-1 du code des relations entre le public et l'administration"));
        d.setMotsCles(Set.of("administration"));
        return d;
    }

    @Test
    @DisplayName("La recherche renvoie une page sérialisée")
    void rechercheNominale() throws Exception {
        Page<LegalDocument> page = new PageImpl<>(List.of(document()));
        given(repository.search(isNull(), isNull(), isNull(), any(Pageable.class))).willReturn(page);

        mockMvc.perform(get("/api/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].reference").value("CE, 12 mars 2024, n° 456789"))
                .andExpect(jsonPath("$.content[0].juridiction").value("Conseil d'État"))
                .andExpect(jsonPath("$.content[0].theme").value("Droit administratif"));
    }

    @Test
    @DisplayName("Les filtres sont transmis au repository")
    void filtresTransmis() throws Exception {
        given(repository.search(eq(Juridiction.CONSEIL_ETAT), eq("Droit administratif"), eq("préfet"),
                any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(document())));

        mockMvc.perform(get("/api/documents")
                        .param("juridiction", "CONSEIL_ETAT")
                        .param("theme", "Droit administratif")
                        .param("q", "préfet"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", org.hamcrest.Matchers.hasSize(1)));
    }

    @Test
    @DisplayName("Un paramètre vide est neutralisé, pas transformé en filtre vide")
    void parametreVideNeutralise() throws Exception {
        given(repository.search(isNull(), isNull(), isNull(), any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/documents").param("theme", "  ").param("q", ""))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Le détail renvoie le texte intégral")
    void detail() throws Exception {
        given(repository.findById(1L)).willReturn(Optional.of(document()));

        mockMvc.perform(get("/api/documents/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.texte").value("Le texte intégral de la décision."))
                .andExpect(jsonPath("$.entete.titre").value("Recours pour excès de pouvoir"));
    }

    @Test
    @DisplayName("Un identifiant inconnu renvoie 404 et non une erreur serveur")
    void detailIntrouvable() throws Exception {
        given(repository.findById(999L)).willReturn(Optional.empty());

        mockMvc.perform(get("/api/documents/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Une juridiction inconnue renvoie 400 avec un message exploitable")
    void juridictionInvalide() throws Exception {
        mockMvc.perform(get("/api/documents").param("juridiction", "TRIBUNAL_IMAGINAIRE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Paramètre invalide"));
    }

    @Test
    @DisplayName("Une taille de page hors bornes est rejetée")
    void tailleDePageHorsBornes() throws Exception {
        mockMvc.perform(get("/api/documents").param("size", "500"))
                .andExpect(status().isBadRequest());
    }
}
