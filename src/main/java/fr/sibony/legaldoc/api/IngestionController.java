package fr.sibony.legaldoc.api;

import fr.sibony.legaldoc.config.BatchConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Déclenchement manuel du job d'ingestion.
 *
 * <p>Le job n'est pas lancé au démarrage de l'application
 * ({@code spring.batch.job.enabled=false}). En production il serait planifié par
 * un ordonnanceur externe, ce qui découple le cycle de vie du batch de celui du
 * service web. Cet endpoint sert au rejeu manuel et à la démonstration.
 */
@RestController
@RequestMapping("/api/ingestion")
@Tag(name = "Ingestion", description = "Pilotage du job d'acquisition")
public class IngestionController {

    private final JobLauncher jobLauncher;
    private final Job ingestionJob;

    public IngestionController(JobLauncher jobLauncher, Job ingestionJob) {
        this.jobLauncher = jobLauncher;
        this.ingestionJob = ingestionJob;
    }

    @PostMapping("/run")
    @Operation(summary = "Lance une exécution du job d'ingestion")
    public ResponseEntity<Map<String, Object>> run() throws Exception {
        // Un JobInstance est identifié par ses paramètres. Sans paramètre
        // variable, Spring Batch refuserait la seconde exécution avec
        // JobInstanceAlreadyCompleteException. L'horodatage rend chaque
        // lancement unique, la déduplication étant assurée côté writer.
        JobParameters parameters = new JobParametersBuilder()
                .addString("declencheur", "api")
                .addLong("horodatage", Instant.now().toEpochMilli())
                .toJobParameters();

        JobExecution execution = jobLauncher.run(ingestionJob, parameters);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("job", BatchConfig.JOB_NAME);
        body.put("executionId", execution.getId());
        body.put("statut", execution.getStatus().toString());
        execution.getStepExecutions().stream().findFirst().ifPresent(step -> {
            body.put("lus", step.getReadCount());
            body.put("ecrits", step.getWriteCount());
            body.put("filtres", step.getFilterCount());
            body.put("ignores", step.getReadSkipCount()
                    + step.getProcessSkipCount() + step.getWriteSkipCount());
        });
        return ResponseEntity.ok(body);
    }
}
