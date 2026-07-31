# legaldoc-pipeline

Chaîne d'acquisition et d'enrichissement de documents juridiques.

Un export XML d'éditeur entre d'un côté, un corpus normalisé, classé et
interrogeable par API sort de l'autre.

**Java 21 · Spring Boot 3.4 · Spring Batch 5 · XSLT 3.0 (Saxon) · PostgreSQL · JUnit 5 · Mockito**

[![CI](https://github.com/mika8787878762816282/legaldoc-pipeline/actions/workflows/ci.yml/badge.svg)](https://github.com/mika8787878762816282/legaldoc-pipeline/actions/workflows/ci.yml)

> Projet personnel, écrit pour démontrer la maîtrise d'une chaîne de traitement
> par lots en Java sur un domaine réel. Le corpus est fictif.

---

## Le problème

Un éditeur juridique reçoit des livraisons XML de plusieurs fournisseurs. Chacun
a son format, sa façon de nommer les juridictions, ses champs manquants. Il faut
en tirer un corpus unique, propre, enrichi, et rejouable sans tout casser quand
une livraison arrive deux fois.

Les trois difficultés réelles ne sont pas techniques mais opérationnelles :

1. **Le format source change** sans prévenir. La traduction doit pouvoir évoluer
   sans redéploiement.
2. **Les données sont sales.** Une date illisible ne doit pas faire perdre le
   document, mais un texte absent doit l'écarter.
3. **Le job est rejoué.** Une reprise après incident ne doit produire aucun
   doublon.

## L'architecture

```
corpus.xml
    │
    ▼  XmlFragmentItemReader          lecture StAX en flux, un document à la fois
  <decision>…</decision>
    │
    ▼  XsltTransformProcessor         XSLT 3.0, Saxon-HE
  <document>…</document>              forme pivot interne
    │
    ▼  CanonicalToEntityProcessor     mapping + normalisation du référentiel
  LegalDocument
    │
    ▼  EnrichmentProcessor            thème, mots-clés, citations, résumé
  LegalDocument enrichi
    │
    ▼  DeduplicatingWriter            écriture idempotente
  PostgreSQL
                                      │
                                      ▼  API REST + Swagger
```

Un seul step, en mode chunk de 25, tolérant aux pannes avec une limite de
10 rejets. Au-delà, c'est le format source qui est en cause : le job s'arrête
plutôt que d'ingérer un corpus silencieusement amputé.

## Démarrer

```bash
docker compose up --build
```

Puis :

```bash
# Lancer une ingestion
curl -X POST http://localhost:8080/api/ingestion/run

# Consulter le corpus
curl "http://localhost:8080/api/documents?theme=Droit%20fiscal"
curl "http://localhost:8080/api/documents/stats"
```

Documentation interactive sur <http://localhost:8080/swagger>.

Sans Docker, avec un PostgreSQL local :

```bash
mvn spring-boot:run
```

Les tests ne demandent ni base ni conteneur, ils tournent sur H2 en mémoire :

```bash
mvn test
```

## Décisions de conception

**Pourquoi XSLT et pas du mapping Java.** Le format source appartient au
fournisseur et change. Une feuille de style s'édite, se relit par un profil
métier et se déploie sans recompiler. Le mapping Java, lui, reste sur la forme
pivot, qui est stable parce qu'elle nous appartient.

**Pourquoi Saxon et pas le processeur du JDK.** Le JDK n'implémente que
XSLT 1.0. Ni `xsl:mode`, ni `xsl:function` typée, ni les séquences. La fabrique
Saxon est donc instanciée explicitement, pas obtenue par `TransformerFactory
.newInstance()` qui prendrait Xalan.

**Pourquoi les mois sont écrits en dur dans la feuille.** Saxon-HE n'embarque pas
les paquets de localisation. `format-date(…, 'fr', …)` retombe sur l'anglais en
préfixant le résultat de `[Language: en]`. Le test
`XsltTransformProcessorTest.construitLaReference` a attrapé exactement ça. Une
table de correspondance explicite donne le même résultat dans tous les
environnements.

**Pourquoi StAX et pas DOM.** Un export réel pèse des centaines de mégaoctets.
DOM charge l'arbre entier en mémoire, StAX avance dans le flux. L'empreinte reste
celle d'un document.

**Pourquoi une tolérance asymétrique.** Référence ou texte absents : le document
est inexploitable, il est filtré. Date ou juridiction illisibles : le document est
conservé, le champ est dégradé. Perdre du contenu pour un défaut de métadonnée
serait le pire des arbitrages sur une chaîne d'acquisition.

**Pourquoi l'enrichissement est derrière une interface.** L'implémentation par
défaut est déterministe et locale : la chaîne complète tourne en intégration
continue sans clé d'API ni réseau. Une seconde implémentation peut déléguer le
résumé et le classement à un modèle de langage, activée par une simple propriété
`legaldoc.enricher`. Le job ne connaît que le contrat.

**Pourquoi la déduplication est dans le writer et pas seulement en base.** La
contrainte d'unicité reste la garde ultime, mais la laisser sauter à chaque
relance transformerait un rejeu banal en incident. Le writer écarte les doublons
dans le chunk et ceux déjà présents en base, ce qui rend le job rejouable sans
nettoyage préalable.

**Pourquoi les tests d'intégration ne sont pas `@Transactional`.** Spring Batch
commite dans ses propres transactions. Une transaction de test ne les annulerait
pas au rollback et donnerait une fausse impression d'isolation. Le nettoyage est
donc explicite, et les lectures qui touchent aux collections paresseuses passent
par un `TransactionTemplate`.

## Tests

45 tests, exécutés à chaque push par GitHub Actions.

| Suite | Ce qu'elle vérifie |
|---|---|
| `CitationExtractorTest` | extraction et normalisation des articles et décisions cités |
| `RuleBasedEnricherTest` | classement thématique, pondération des termes composés, résumé |
| `XsltTransformProcessorTest` | la vraie feuille XSLT, pas une simulation |
| `CanonicalToEntityProcessorTest` | règles de tolérance et de filtrage |
| `LegalDocumentControllerTest` | contrat HTTP, sérialisation, codes d'erreur |
| `IngestionJobIntegrationTest` | la chaîne complète et l'idempotence du job |

Deux bugs réels ont été trouvés par cette suite pendant l'écriture : la
localisation silencieusement absente de Saxon-HE, et une classe de caractères
trop gourmande qui avalait le point final dans les numéros de décision.

## API

| Méthode | Route | Rôle |
|---|---|---|
| `POST` | `/api/ingestion/run` | lance une exécution du job |
| `GET` | `/api/documents` | recherche paginée, filtres juridiction, thème, texte libre |
| `GET` | `/api/documents/{id}` | document complet, texte intégral |
| `GET` | `/api/documents/stats` | répartition par thème et par juridiction |
| `GET` | `/actuator/health` | sonde de vivacité |
| `GET` | `/swagger` | documentation interactive |

Les erreurs suivent la RFC 7807. Une juridiction inconnue renvoie une 400
explicite, jamais une trace serveur.

## Configuration

| Variable | Défaut | Rôle |
|---|---|---|
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/legaldoc` | connexion |
| `DATABASE_USER` / `DATABASE_PASSWORD` | `legaldoc` | identifiants |
| `LEGALDOC_ENRICHER` | `rules` | stratégie d'enrichissement |
| `LEGALDOC_CORPUS` | `classpath:data/sample-corpus.xml` | corpus à ingérer |
| `PORT` | `8080` | port d'écoute |

## Ce qui reste ouvert

Assumé plutôt que caché :

- Le reader n'est pas *restartable* : une reprise repart du début du fichier.
  Acceptable ici parce que le job est idempotent, à revoir sur des corpus très
  volumineux avec un `ExecutionContext` porteur de l'offset.
- L'enrichissement par modèle de langage est défini par son interface mais
  l'implémentation n'est pas fournie : elle exigerait une clé d'API et rendrait
  la chaîne non déterministe en intégration continue.
- Le classement thématique repose sur un lexique. C'est volontairement simple et
  explicable ; un modèle ferait mieux sur les cas ambigus.

---

Michael Sibony · [sibony.vercel.app](https://sibony.vercel.app)
