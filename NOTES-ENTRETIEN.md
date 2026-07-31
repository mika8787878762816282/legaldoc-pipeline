# Notes de révision

Questions probables en entretien sur ce projet, avec la réponse ancrée dans le
code. À lire avant de parler du repo.

---

## Spring Batch

**Job, Step, Chunk, quelle différence ?**
Un `Job` est l'unité d'exécution, composé de `Step`. Un step en mode chunk lit
N items, les traite un par un, puis remet le lot au writer dans **une seule
transaction**. Ici : un job `ingestionJob`, un step `ingestionStep`, chunk de 25.
Voir `BatchConfig`.

**Pourquoi 25 et pas 1000 ?**
Le chunk est la taille de la transaction. Plus il est grand, moins on paie de
commits, mais plus un rollback coûte cher puisqu'il rejoue tout le lot. 25 est un
compromis. La bonne valeur se mesure sur le temps de traitement réel par
document, elle ne se choisit pas par principe.

**Que fait `.faultTolerant().skip(Exception.class).skipLimit(10)` ?**
Un item qui lève une exception est écarté au lieu de faire tomber le step.
Au-delà de 10 rejets, le step échoue. Le raisonnement : un document mal formé est
normal, cent documents mal formés veulent dire que le format source a changé, et
il vaut mieux s'arrêter que livrer un corpus amputé sans le savoir.

**Différence entre `readCount`, `filterCount`, `writeCount` et `skipCount` ?**
`readCount` = items lus. `filterCount` = items pour lesquels le processor a rendu
`null`. `writeCount` = items **remis au writer**, pas lignes insérées.
`skipCount` = items écartés par la politique de skip.
Piège classique, présent dans le test `ingestionComplete` : le writer déduplique,
donc `writeCount` vaut 7 alors que la base contient 6 lignes.

**Pourquoi un `CompositeItemProcessor` ?**
Pour enchaîner trois traitements testables séparément : XSLT, mapping,
enrichissement. Si l'un rend `null`, les suivants ne sont pas appelés et l'item
est filtré. Ses génériques sont bruts parce que les types intermédiaires diffèrent
(`String` → `String` → `LegalDocument`), c'est une limite connue de l'API.

**`ItemReader` ou `ItemStreamReader` ?**
`ItemStreamReader` ajoute `open`, `update`, `close`. Spring Batch peut alors
ouvrir et fermer le flux autour du step, et libérer la ressource même si le job
échoue. Un reader de fichier doit toujours l'implémenter.

**Pourquoi le job n'est-il pas relançable avec les mêmes paramètres ?**
Un `JobInstance` est identifié par ses `JobParameters`. Relancer un job terminé
avec les mêmes paramètres lève `JobInstanceAlreadyCompleteException`. D'où
l'horodatage ajouté dans `IngestionController`, l'idempotence étant assurée
ailleurs, côté writer.

---

## XSLT et XML

**Pourquoi Saxon et pas le processeur du JDK ?**
Le JDK n'implémente que XSLT 1.0 via Xalan. `xsl:mode`, `xsl:function` typée et
les séquences sont du 2.0 et du 3.0. La fabrique Saxon est donc instanciée
explicitement, pas via `TransformerFactory.newInstance()`.

**`Templates` contre `Transformer`, pourquoi les deux ?**
`Templates` est la feuille **compilée**, thread-safe et réutilisable.
`Transformer` ne l'est pas. On compile une fois au démarrage, on crée un
`Transformer` par item. Compiler à chaque item serait le principal goulet.

**Que fait `<xsl:mode on-no-match="shallow-skip"/>` ?**
Nouveauté 3.0. Tout nœud non traité par une règle explicite est ignoré au lieu
d'être recopié par la règle par défaut. Cela évite que du balisage source non
prévu fuite dans le résultat. Testé par `pasDeFuiteDeBalisage`.

**Pourquoi StAX et pas DOM ?**
DOM charge l'arbre complet. Un export réel se compte en centaines de mégaoctets.
StAX avance dans le flux, l'empreinte mémoire reste celle d'un document.

**Quelle protection contre les attaques XML ?**
`SUPPORT_DTD` et `IS_SUPPORTING_EXTERNAL_ENTITIES` à `false` dans
`XmlFragmentItemReader.open`. Cela ferme XXE et la bombe entité, le corpus venant
d'un tiers.

---

## Spring Boot et JPA

**Pourquoi `open-in-view: false` ?**
Par défaut Spring garde la session Hibernate ouverte pendant le rendu de la vue.
Résultat : les collections paresseuses se chargent en dehors de la couche
service, les N+1 deviennent invisibles et se paient en production. Fermer la vue
force à décider explicitement quoi charger.

**Pourquoi un DTO et pas l'entité en réponse ?**
L'entité porte des collections paresseuses et l'identité technique. La sérialiser
expose le schéma de base et provoque des `LazyInitializationException` dès que la
transaction est fermée. `LegalDocumentDto` fixe le contrat exposé.

**Pourquoi `ddl-auto: validate` avec Flyway ?**
Flyway est propriétaire du schéma, Hibernate se contente de vérifier qu'il
correspond au modèle. `update` en production laisse Hibernate modifier la base au
démarrage, ce qui n'est ni versionné ni réversible.

**Pourquoi `hibernate.jdbc.batch_size` aligné sur la taille de chunk ?**
Pour que le `saveAll` d'un chunk parte en un seul aller-retour groupé plutôt
qu'en 25 insertions unitaires.

---

## Tests

**Pourquoi les tests d'intégration ne sont-ils pas `@Transactional` ?**
Spring Batch commite dans ses propres transactions. Une transaction de test ne
les annulerait pas au rollback : l'isolation serait illusoire et les tests
s'influenceraient. Le nettoyage est explicite dans `@BeforeEach`, et les lectures
qui touchent aux collections paresseuses passent par un `TransactionTemplate`.

**`@WebMvcTest` contre `@SpringBootTest` ?**
`@WebMvcTest` ne charge que la couche web, le repository est simulé par
`@MockitoBean`. C'est rapide et cela teste le contrat HTTP. `@SpringBootTest`
charge le contexte complet, réservé au test de la chaîne réelle.

**Quels bugs cette suite a-t-elle réellement trouvés ?**
Deux, pendant l'écriture. Saxon-HE n'embarque pas les paquets de localisation :
`format-date(…, 'fr', …)` produisait `[Language: en]12 March 2024`. Et la classe
de caractères `[0-9.\-]` du motif de décision avalait le point final de la
phrase, sortant `n° 21-15.402.` au lieu de `n° 21-15.402`.

---

## Ce qu'il faut savoir dire honnêtement

Si on demande l'expérience Java professionnelle : le dire. Ce projet est un
projet personnel, écrit pour cette candidature, sur un domaine choisi parce qu'il
correspond au besoin. Ce qu'il démontre est vrai : la chaîne tourne, elle est
testée, elle est déployée, et chaque décision de conception peut être défendue.

Ce qui est réellement acquis par ailleurs, et transférable : les traitements par
lots, les files de travaux, la modélisation PostgreSQL, l'acquisition et
l'enrichissement de contenus, l'intégration de modèles de langage, React et
Next.js, la chaîne CI/CD.
