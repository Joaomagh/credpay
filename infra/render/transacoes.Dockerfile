# Imagem da API de cobranças para o Render Free (perfil public-platform).
# Contexto de build: raiz do repositório. Testes e checkstyle rodam no CI antes do merge; aqui só empacotamos.

# Build: Maven 3.9.16 (mesma versão do wrapper) com Temurin 21. Não vai para a imagem final.
FROM maven:3.9.16-eclipse-temurin-21@sha256:99e61abcff91a9b1333463bd8451fb18495d6eba9250ac66a338b518f8278320 AS build
WORKDIR /build/transacoes-service
COPY transacoes-service/pom.xml ./
COPY transacoes-service/src/main ./src/main
RUN mvn -B --no-transfer-progress -DskipTests -Dcheckstyle.skip=true -Djacoco.skip=true package \
    && cp target/transacoes-service-0.0.1-SNAPSHOT.jar /build/app.jar

# Runtime: mesma JRE fixada e inventariada da imagem do Compose, sem root.
FROM eclipse-temurin:21.0.13_9-jre-ubi10-minimal@sha256:6be4b394b6e718bcebce12a579576ea82f9a5bffed0e7bd7445ea1ba416c260a
WORKDIR /app
COPY --from=build /build/app.jar /app/app.jar
USER 10001:10001
ENV SPRING_PROFILES_ACTIVE=public-platform
EXPOSE 10000
# 512 MB e 0,1 CPU no Free: heap limitado, GC serial e JIT C1 para reduzir memória e tempo de início.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", \
    "-XX:ReservedCodeCacheSize=48m", "-XX:MaxMetaspaceSize=192m", "-Xss512k", \
    "-Djava.security.egd=file:/dev/./urandom", "-jar", "/app/app.jar"]
