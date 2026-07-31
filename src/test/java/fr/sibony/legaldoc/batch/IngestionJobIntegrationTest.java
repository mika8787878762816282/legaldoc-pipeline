package fr.sibony.legaldoc.batch;

import fr.sibony.legaldoc.domain.Juridiction;
import fr.sibony.legaldoc.domain.LegalDocument;
import fr.sibony.legaldoc.repository.LegalDocumentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.test.JobLauncherTestUtils;
import org.springframework.batch.test.context.SpringBatchTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exécute le job complet sur le corpus de démonstration, base H2 en mémoire.
 *
 * <p>C'est le test qui compte : il vérifie l'enchaînement réel lecture StAX,
 * transformation XSLT, mapping, enrichissement, écriture dédupliquée. Les tests
 * unitaires valident chaque maillon, celui-ci valide la chaîne.
 *
 * <p><b>Pas de {@code @Transactional} sur la classe</b>, volontairement. Spring
 * Batch commite dans ses propres transactions : une transaction de test ne les
 * annulerait pas au rollback et donnerait une fausse impression d'isolation.
 * Le nettoyage est donc explicite avant chaque test. Les lectures qui touchent
 * aux collections paresseuses passent par un {@link TransactionTemplate}.
 */
@SpringBootTest
@SpringBatchTest
@ActiveProfiles("test")
class IngestionJobIntegrationTest {

    @Autowired
    private JobLauncherTestUtils jobLauncherTestUtils;

    @Autowired
    private LegalDocumentRepository repository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void nettoyer() {
        repository.deleteAll();
    }

    private JobParameters parameters() {
        return new JobParametersBuilder()
                .addLong("horodatage", Instant.now().toEpochMilli())
                .addString("test", getClass().getSimpleName())
                .toJobParameters();
    }

    @Test
    @DisplayName("Le job ingère le corpus et écarte le doublon à l'écriture")
    void ingestionComplete() throws Exception {
        JobExecution execution = jobLauncherTestUtils.launchJob(parameters());

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);

        StepExecution step = execution.getStepExecutions().iterator().next();
        // 7 décisions dans le corpus, aucune n'est filtrée par les processeurs.
        // writeCount compte les items REMIS au writer, pas les lignes insérées :
        // la déduplication se voit donc en base, pas dans ce compteur.
        assertThat(step.getReadCount()).isEqualTo(7);
        assertThat(step.getWriteCount()).isEqualTo(7);
        assertThat(step.getFilterCount()).isZero();

        assertThat(repository.count()).isEqualTo(6);
    }

    @Test
    @DisplayName("Tous les documents ingérés sont enrichis")
    void tousEnrichis() throws Exception {
        jobLauncherTestUtils.launchJob(parameters());

        List<LegalDocument> documents = repository.findAll();
        assertThat(documents).hasSize(6);
        assertThat(documents).allSatisfy(d -> {
            assertThat(d.getReference()).isNotBlank();
            assertThat(d.getTexte()).isNotBlank();
            assertThat(d.getTheme()).isNotBlank();
        });
    }

    @Test
    @DisplayName("Les libellés de juridiction non normalisés sont ramenés au référentiel")
    void normaliseLesJuridictions() throws Exception {
        jobLauncherTestUtils.launchJob(parameters());

        // "Conseil d'Etat" et "conseil d etat" doivent tomber sur la même valeur.
        long conseilEtat = repository.findAll().stream()
                .filter(d -> d.getJuridiction() == Juridiction.CONSEIL_ETAT)
                .count();

        assertThat(conseilEtat).isEqualTo(2);
    }

    @Test
    @DisplayName("Un document sans date et sans intitulé entre quand même dans le corpus")
    void toleranceSurLesMetadonnees() throws Exception {
        jobLauncherTestUtils.launchJob(parameters());

        assertThat(repository.findAll())
                .anySatisfy(d -> {
                    assertThat(d.getTitre()).isEqualTo("Sans intitulé");
                    assertThat(d.getDateDecision()).isNull();
                });
    }

    @Test
    @DisplayName("L'enrichissement remonte les articles cités et le thème")
    void extraitLesCitations() throws Exception {
        jobLauncherTestUtils.launchJob(parameters());

        transactionTemplate.executeWithoutResult(status -> {
            LegalDocument decision = repository
                    .findByReference("CE, 12 mars 2024, n° 456789")
                    .orElseThrow();

            assertThat(decision.getTheme()).isEqualTo("Droit administratif");
            assertThat(decision.getCitations())
                    .anyMatch(c -> c.startsWith("article L. 121-1 du code des relations"));
        });
    }

    @Test
    @DisplayName("Rejouer le job ne crée aucun doublon")
    void jobIdempotent() throws Exception {
        jobLauncherTestUtils.launchJob(parameters());
        long apresPremierPassage = repository.count();
        assertThat(apresPremierPassage).isEqualTo(6);

        JobExecution second = jobLauncherTestUtils.launchJob(parameters());

        assertThat(second.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(repository.count()).isEqualTo(apresPremierPassage);
    }
}
