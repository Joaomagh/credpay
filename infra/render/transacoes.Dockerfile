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
COPY --from=build /build/app.jar /tmp/app.jar
# CDS (Class Data Sharing): o Render Free tem 0,1 CPU e a maior parte do início é carregar/verificar classes.
# O treino sobe o contexto Spring até o refresh SEM banco (Flyway e validação JPA desligados só aqui, sem conexão)
# e grava as classes usadas em application.jsa. Os valores abaixo existem apenas neste RUN e não ficam na imagem.
RUN java -Djarmode=tools -jar /tmp/app.jar extract --destination /app/application && rm /tmp/app.jar \
    && SPRING_PROFILES_ACTIVE=public-platform \
       CREDPAY_ORIGIN_TOKEN=cds-training-only-not-a-secret-0123456789abcdefghijklmnopqrstuv \
       SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:1/cds_training \
       SPRING_FLYWAY_ENABLED=false SPRING_JPA_HIBERNATE_DDL_AUTO=none \
       SPRING_JPA_DATABASE_PLATFORM=org.hibernate.dialect.PostgreSQLDialect \
       SPRING_JPA_PROPERTIES_HIBERNATE_BOOT_ALLOW_JDBC_METADATA_ACCESS=false \
       PORT=10000 \
       java -XX:ArchiveClassesAtExit=/app/application.jsa -Dspring.context.exit=onRefresh \
         -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -jar /app/application/app.jar \
    && test -s /app/application.jsa
USER 10001:10001
ENV SPRING_PROFILES_ACTIVE=public-platform
EXPOSE 10000
# 512 MB e 0,1 CPU no Free: heap limitado, GC serial e o arquivo CDS gerado acima. O JIT C2 fica ligado: só com C1
# o PBKDF2 de cadastro/login (600 mil iterações) levava ~1,4 s por núcleo, ~14 s com 0,1 CPU; com C2, ~0,15 s.
# Limiares do C2 10x maiores: o código do início (executado poucas vezes) fica no C1 e não disputa a CPU; o SHA-256
# do PBKDF2 roda milhões de vezes por hash e chega ao C2 já no primeiro login.
ENTRYPOINT ["java", "-XX:SharedArchiveFile=/app/application.jsa", "-XX:MaxRAMPercentage=60", "-XX:+UseSerialGC", \
    "-XX:Tier4InvocationThreshold=50000", "-XX:Tier4MinInvocationThreshold=6000", \
    "-XX:Tier4CompileThreshold=150000", "-XX:Tier4BackEdgeThreshold=400000", \
    "-XX:ReservedCodeCacheSize=48m", "-XX:MaxMetaspaceSize=192m", "-Xss512k", \
    "-Djava.security.egd=file:/dev/./urandom", "-jar", "/app/application/app.jar"]
