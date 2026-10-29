# syntax=docker/dockerfile:1
FROM node:24-bookworm-slim AS frontend
RUN npm install --global pnpm@11.8.0
WORKDIR /source
COPY frontend/package.json frontend/pnpm-lock.yaml frontend/pnpm-workspace.yaml ./frontend/
RUN --mount=type=cache,target=/root/.local/share/pnpm/store cd frontend && pnpm install --frozen-lockfile
COPY frontend ./frontend
COPY email-templates ./email-templates
RUN cd frontend && pnpm build
RUN --mount=type=cache,target=/root/.local/share/pnpm/store cd email-templates && pnpm install --frozen-lockfile && pnpm build

FROM maven:3.9-eclipse-temurin-25 AS backend
WORKDIR /dependency
RUN git clone --depth 1 --branch v0.2.1 https://github.com/roll-w/web-common-starter.git .
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -f web-common-parent/pom.xml install -DskipTests
WORKDIR /source
COPY . .
COPY --from=frontend /source/frontend/dist ./frontend/dist
COPY --from=frontend /source/server/src/main/resources/email_templates ./server/src/main/resources/email_templates
RUN --mount=type=cache,target=/root/.m2 --mount=type=cache,target=/root/.gradle sh gradlew --no-daemon --no-configuration-cache --max-workers=4 :server:bootJar
RUN cp server/build/libs/server-*.jar /tmp/stoxio.jar

FROM eclipse-temurin:25-jre AS runtime
WORKDIR /app/stoxio
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
RUN groupadd --gid 10001 stoxio && useradd --uid 10001 --gid stoxio --no-create-home stoxio && mkdir data logs conf && ln -s ../data/filtertable conf/filtertable && chown -R stoxio:stoxio /app/stoxio
COPY --from=backend /tmp/stoxio.jar ./lib/stoxio.jar
USER stoxio
ENV JAVA_TOOL_OPTIONS="-Xms256m -Xmx2g -XX:ActiveProcessorCount=4"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "lib/stoxio.jar"]
CMD ["start"]
