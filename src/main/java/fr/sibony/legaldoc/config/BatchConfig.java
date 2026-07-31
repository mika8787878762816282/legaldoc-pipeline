package fr.sibony.legaldoc.config;

import fr.sibony.legaldoc.batch.CanonicalToEntityProcessor;
import fr.sibony.legaldoc.batch.DeduplicatingWriter;
import fr.sibony.legaldoc.batch.EnrichmentProcessor;
import fr.sibony.legaldoc.batch.IngestionJobListener;
import fr.sibony.legaldoc.batch.XmlFragmentItemReader;
import fr.sibony.legaldoc.batch.XsltTransformProcessor;
import fr.sibony.legaldoc.domain.LegalDocument;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.batch.item.support.CompositeItemProcessor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.transaction.PlatformTransactionManager;

import javax.xml.transform.TransformerException;
import java.util.List;

/**
 * Câblage du job d'ingestion.
 *
 * <p>Un seul step, en mode chunk. Le découpage en trois processeurs enchaînés
 * n'est pas cosmétique : chacun est testable isolément, et le
 * {@code CompositeItemProcessor} garantit qu'un {@code null} rendu par l'un
 * d'eux court-circuite les suivants et filtre l'item.
 *
 * <p>Taille de chunk à 25. C'est le compromis habituel : assez grand pour
 * amortir le coût d'une transaction, assez petit pour qu'un rollback ne
 * réexpédie pas des centaines d'items. À ajuster au vu du temps de traitement
 * réel par document, pas par principe.
 */
@Configuration
public class BatchConfig {

    public static final String JOB_NAME = "ingestionJob";
    private static final int CHUNK_SIZE = 25;

    @Bean
    public Resource stylesheetResource(
            @Value("classpath:xslt/raw-to-canonical.xsl") Resource stylesheet) {
        return stylesheet;
    }

    @Bean
    public XsltTransformProcessor xsltTransformProcessor(Resource stylesheetResource)
            throws TransformerException {
        return new XsltTransformProcessor(stylesheetResource);
    }

    @Bean
    public XmlFragmentItemReader corpusReader(
            @Value("${legaldoc.corpus:classpath:data/sample-corpus.xml}") Resource corpus) {
        return new XmlFragmentItemReader(corpus, "decision");
    }

    /**
     * Chaîne XSLT puis mapping puis enrichissement.
     *
     * <p>Les génériques du {@code CompositeItemProcessor} sont volontairement
     * bruts : les types intermédiaires diffèrent (String, String, LegalDocument),
     * la composition ne peut donc pas être typée bout en bout. C'est la limite
     * connue de l'API, assumée ici plutôt que contournée par des classes ponts.
     */
    @Bean
    @SuppressWarnings({"unchecked", "rawtypes"})
    public ItemProcessor<String, LegalDocument> ingestionProcessor(
            XsltTransformProcessor xslt,
            CanonicalToEntityProcessor mapping,
            EnrichmentProcessor enrichment) {

        CompositeItemProcessor composite = new CompositeItemProcessor();
        composite.setDelegates(List.of(xslt, mapping, enrichment));
        return composite;
    }

    @Bean
    public Step ingestionStep(JobRepository jobRepository,
                              PlatformTransactionManager transactionManager,
                              XmlFragmentItemReader corpusReader,
                              ItemProcessor<String, LegalDocument> ingestionProcessor,
                              DeduplicatingWriter writer) {

        return new StepBuilder("ingestionStep", jobRepository)
                .<String, LegalDocument>chunk(CHUNK_SIZE, transactionManager)
                .reader(corpusReader)
                .processor(ingestionProcessor)
                .writer(writer)
                .faultTolerant()
                // Un document mal formé ne doit pas faire tomber la livraison
                // entière. Au-delà de 10 rejets, c'est le format source qui est
                // en cause : on arrête et on alerte plutôt que d'ingérer un
                // corpus silencieusement amputé.
                .skip(Exception.class)
                .skipLimit(10)
                .build();
    }

    @Bean
    public Job ingestionJob(JobRepository jobRepository,
                            Step ingestionStep,
                            IngestionJobListener listener) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .listener(listener)
                .start(ingestionStep)
                .build();
    }
}
