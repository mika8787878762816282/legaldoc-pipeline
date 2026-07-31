package fr.sibony.legaldoc.batch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;
import org.springframework.batch.core.StepExecution;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Journalise le bilan du job.
 *
 * <p>Les compteurs de Spring Batch sont la première chose qu'on regarde quand
 * une livraison paraît incomplète. Les exposer en clair en fin de job évite
 * d'aller les chercher dans les tables BATCH_STEP_EXECUTION.
 */
@Component
public class IngestionJobListener implements JobExecutionListener {

    private static final Logger log = LoggerFactory.getLogger(IngestionJobListener.class);

    @Override
    public void beforeJob(JobExecution jobExecution) {
        log.info("Démarrage du job {} [{}]",
                jobExecution.getJobInstance().getJobName(), jobExecution.getId());
    }

    @Override
    public void afterJob(JobExecution jobExecution) {
        LocalDateTime start = jobExecution.getStartTime();
        LocalDateTime end = jobExecution.getEndTime();
        String duree = (start != null && end != null)
                ? Duration.between(start, end).toMillis() + " ms"
                : "durée inconnue";

        for (StepExecution step : jobExecution.getStepExecutions()) {
            log.info("""
                    Bilan {} : statut={} durée={}
                      lus={} filtrés={} écrits={} ignorés={} (lecture={}, traitement={}, écriture={})""",
                    step.getStepName(),
                    jobExecution.getStatus(),
                    duree,
                    step.getReadCount(),
                    step.getFilterCount(),
                    step.getWriteCount(),
                    step.getReadSkipCount() + step.getProcessSkipCount() + step.getWriteSkipCount(),
                    step.getReadSkipCount(),
                    step.getProcessSkipCount(),
                    step.getWriteSkipCount());
        }

        if (!jobExecution.getAllFailureExceptions().isEmpty()) {
            jobExecution.getAllFailureExceptions()
                    .forEach(t -> log.error("Échec du job", t));
        }
    }
}
