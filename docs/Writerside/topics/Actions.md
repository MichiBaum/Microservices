# Actions

There are multiple Github actions under ``/.github/workflows``.


## contributors.yml (Update contributors in README.md)
Responsible to update contributors in Readme.md.

## build-and-publish.yaml (Build and Publish)
Triggered on Git tag pushes (`*`). Runs two parallel jobs:
- **Docker containers**: Builds the Angular frontend and publishes microservice container images to Docker Hub via Maven Jib (`-Ppublish-image`).
- **Maven packages**: Verifies that the Git tag matches the non-snapshot POM version, then atomically publishes the parent POM (`com.michibaum:microservice`), the standalone BOM (`com.michibaum:microservices-bom`), and all 9 libraries and Spring Boot starters (with source JARs and Spring configuration metadata via `-Ppublish-packages`) to GitHub Packages (`https://maven.pkg.github.com/MichiBaum/Microservices`).

## labeler.yml (Pull Request Labeler)
Responsible to label pull requests with what has changed.

## osv-scanner.yml (OSV-Scanner PR Scan)
Google OSV scanner is responsible to find dependencies that are vulnerable.

## sonarqube.yml (SonarQube Analysis)
Responsible to do a static code analysis.

## writerside.yml
Published the writersite documentation.