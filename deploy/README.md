# Deployment

## Containers on one machine

`docker compose up --build` from the repository root starts everything, see the main README. The optional profile
`gateway` adds an nginx entry point on port 8080 that routes by path (`deploy/gateway/default.conf`):

```bash
docker compose --profile gateway up -d gateway
```

## GitHub Actions

`.github/workflows/ci.yml` runs the tests and, on `main`, builds the images into GitHub Container Registry.
