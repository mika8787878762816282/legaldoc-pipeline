# Build multi-étapes : l'image finale ne contient ni Maven, ni sources, ni cache.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Les dépendances sont résolues avant la copie des sources : tant que le pom ne
# change pas, cette couche est réutilisée et le build est nettement plus rapide.
#
# `dependency:resolve` et non `dependency:go-offline` : go-offline tente aussi
# de récupérer les dépendances OPTIONNELLES de l'arbre, dont certaines déclarées
# par Saxon n'existent plus en dépôt central (axiom 1.2.15). Elles ne servent
# ni à la compilation ni au runtime, mais elles font échouer l'étape.
COPY pom.xml .
RUN mvn -B -q dependency:resolve

COPY src ./src
RUN mvn -B -q clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# Pas de root dans le conteneur.
RUN addgroup -S app && adduser -S app -G app
USER app

COPY --from=build /build/target/*.jar app.jar

EXPOSE 8080

# MaxRAMPercentage plutôt qu'un Xmx en dur : la JVM s'adapte à la limite mémoire
# du conteneur, qui varie d'un environnement à l'autre.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC"

HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
  CMD wget -q --spider http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
