FROM --platform=$BUILDPLATFORM golang:1.27-alpine AS build
WORKDIR /src
COPY go.mod *.go ./
ARG TARGETOS TARGETARCH
RUN CGO_ENABLED=0 GOOS=$TARGETOS GOARCH=$TARGETARCH go build -trimpath -ldflags="-s -w" -o /coffee-server .

FROM alpine:3.25
COPY --from=build /coffee-server /coffee-server
# news.txt, and in a release also the APK for the phones
COPY app /app
ENV DATA=/data APP=/app
EXPOSE 8420
VOLUME /data
USER 1000:1000
HEALTHCHECK --interval=60s --timeout=5s --start-period=5s CMD wget -qO- http://127.0.0.1:8420/health || exit 1
ENTRYPOINT ["/coffee-server"]
