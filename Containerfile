FROM eclipse-temurin:25-jre-alpine AS builder

ARG STOXIO_VERSION="0.1.0"
ARG CTX_PATH="./build/dist/"

ADD ${CTX_PATH}stoxio-${STOXIO_VERSION}-dist.tar.gz /app
RUN mv /app/stoxio-${STOXIO_VERSION} /app/stoxio

FROM eclipse-temurin:25-jre-alpine

ARG STOXIO_VERSION="0.1.0"

LABEL org.opencontainers.image.authors="rollw"
LABEL org.opencontainers.image.title="Stoxio"
LABEL org.opencontainers.image.description="Stoxio is a stock analysis platform with AI agent capabilities."
LABEL org.opencontainers.image.url="https://github.com/lamprism/stoxio"
LABEL org.opencontainers.image.source="https://github.com/lamprism/stoxio"
LABEL org.opencontainers.image.version="${STOXIO_VERSION}"
LABEL org.opencontainers.image.licenses="Apache-2.0"
LABEL org.opencontainers.image.vendor="RollW"
LABEL org.opencontainers.image.documentation="https://github.com/lamprism/stoxio/blob/main/README.md"

COPY --from=builder /app/stoxio /app/stoxio

ENV PATH="/app/stoxio/bin:$PATH"
WORKDIR /app/stoxio

EXPOSE 6900

ENTRYPOINT ["stoxio"]
CMD ["start"]
