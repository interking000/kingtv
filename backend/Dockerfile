# Stage 1: Build
# SECURITY: Pinned base image version for reproducible builds
FROM golang:1.27.5-alpine AS builder

RUN apk add --no-cache git

WORKDIR /app

COPY . .

ARG APP_VERSION=dev
RUN BUILD_DATE=$(date -u +%Y-%m-%dT%H:%M:%SZ) && \
    GOFLAGS=-mod=mod go build \
      -ldflags "-X github.com/kingtv/backend/internal/version.Version=${APP_VERSION} -X github.com/kingtv/backend/internal/version.BuildDate=${BUILD_DATE}" \
      -o kingtv ./cmd/server/main.go

# Stage 2: Runtime
# SECURITY: Pinned base image version for reproducible builds
FROM alpine:3.19.4

RUN apk add --no-cache ffmpeg ca-certificates tzdata su-exec

# Create non-root user
RUN addgroup -S kingtv && adduser -S kingtv -G kingtv

WORKDIR /app

COPY --from=builder /app/kingtv .
COPY entrypoint.sh /app/entrypoint.sh
RUN chmod +x /app/entrypoint.sh

RUN mkdir -p /media/uploads /media/vod /media/thumbnails /media/logos /media/live /media/channels /media/local && \
    chown -R kingtv:kingtv /media

EXPOSE 8080

# Entrypoint fixes permissions on mounted volumes then drops to kingtv user
ENTRYPOINT ["/app/entrypoint.sh"]
CMD ["./kingtv"]
