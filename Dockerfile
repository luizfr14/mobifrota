# Imagem para publicar o Mobi Frota (ex.: Render). Tela e API ficam no mesmo endereço.
# Segredos (banco, chave HERE) NÃO entram na imagem: são variáveis de ambiente do serviço de hospedagem.

# 1) Tela (React + Vite)
FROM node:22.12.0-bookworm-slim AS tela
WORKDIR /tela
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# 2) Backend (Spring Boot) com a tela embutida em /static
FROM maven:3.9.9-eclipse-temurin-21 AS backend
WORKDIR /app
COPY pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY src ./src
COPY --from=tela /tela/dist ./src/main/resources/static
RUN mvn -q -B -DskipTests package

# 3) Execução
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=backend /app/target/*.jar app.jar
# Plano grátis tem pouca memória (512 MB): limita o Java a 75% dela.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -Xss512k"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
