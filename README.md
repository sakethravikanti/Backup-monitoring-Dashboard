# Backup-monitoring-Dashboard
Application to monitor backups,create excel reports based on the data,stores data of two previous months of data about the daily backups and 4 months of monthly backups.Uses MySQL database as Rational database management system and java as the language.
# Backup Monitor

A web dashboard that monitors scheduled database and application backups across remote Linux servers over SSH. It shows backup history at a glance, flags missing or stale backups, and exports audit reports to Excel.

Built with **Java 21, Spring Boot 3, Thymeleaf and MySQL**, and packaged for **Docker** and **Kubernetes** with a **GitHub Actions** pipeline.

<!-- TODO: add 2-3 screenshots (dashboard, history view, Excel report) in a docs/ folder and link them here -->

## Features

- **Remote backup monitoring over SSH.** Connects to target servers with JSch and checks backup files without installing agents on them.
- **Historical dashboard.** Thymeleaf UI with 30-day and four-month views of backup status per server.
- **Excel audit reports.** Generates downloadable reports with Apache POI for operational tracking.
- **Scheduled checks and manual sync.** Background jobs run on a schedule, and administrators can trigger a sync on demand.
- **Validation and error handling.** JSR-303 bean validation on inputs and global exception handling for consistent error responses.

## Architecture

```
Browser --> Spring Boot app (Thymeleaf UI, scheduler, report generator)
                |                         |
                | JDBC                    | SSH (JSch)
                v                         v
             MySQL                 Remote backup servers
```

## Tech stack

| Area | Tools |
|------|-------|
| Application | Java 21, Spring Boot 3, Spring Data JPA, Thymeleaf, Bean Validation |
| Integrations | JSch (SSH), Apache POI (Excel) |
| Database | MySQL 8 |
| Containers | Docker (multi-stage build, non-root user), Docker Compose |
| Orchestration | Kubernetes via a Helm chart (tested on k3s/k3d) |
| CI/CD | GitHub Actions, Trivy image scan, GitHub Container Registry |

## Run with Docker Compose

Requires Docker.

```bash
cp .env.example .env        # set your own passwords
docker compose up --build
```

Open http://localhost:8080.

## Run on Kubernetes

Requires `kubectl`, `helm` and a cluster (for local use: [k3d](https://k3d.io)).

```bash
k3d cluster create bm -p "8081:80@loadbalancer"

helm install bm helm/backupsmonitor \
  --set image.repository=ghcr.io/<owner>/<repo> \
  --set secrets.dbPassword=<password> \
  --set secrets.dbRootPassword=<root-password>

kubectl port-forward svc/bm-backupsmonitor 8080:8080
```

The chart deploys the app, a MySQL StatefulSet with a persistent volume, a Secret for credentials, resource limits, a non-root security context, and an optional Ingress (Traefik by default).

## CI/CD

On every push to `main`, `.github/workflows/ci.yml`:

1. Runs the Maven build and tests against a MySQL service container.
2. Builds the Docker image.
3. Scans it with Trivy for HIGH and CRITICAL vulnerabilities.
4. Pushes the image to GitHub Container Registry, tagged with the commit SHA and `latest`.

## Configuration

Settings are read from environment variables, so no credentials are stored in the repository.

| Variable | Purpose |
|----------|---------|
| `SPRING_DATASOURCE_URL` | JDBC URL of the MySQL database |
| `SPRING_DATASOURCE_USERNAME` | Database user |
| `SPRING_DATASOURCE_PASSWORD` | Database password |

<!-- TODO: document how SSH target servers and backup paths are configured in this app -->

## Roadmap

- Spring Boot Actuator health endpoints and Prometheus metrics
- Grafana dashboards and alerts for failed or stale backups
- Terraform module to provision a k3s host on AWS
- Upgrade to a currently supported Spring Boot release and enforce the Trivy scan as a build gate
