# URL Shortener tasks. Run `just` to list them.

# Images are tagged with the current git commit, plus "-dirty" when there are
# uncommitted changes. compose.yaml reads IMAGE_TAG.
export IMAGE_TAG := `git describe --always --dirty`
image := "url-shortener-sb:" + IMAGE_TAG
# Use the Maven wrapper when its settings are present, otherwise a local Maven.
mvn := if path_exists(".mvn/wrapper/maven-wrapper.properties") == "true" { "./mvnw" } else { "mvn" }

# List the recipes
default:
    @just --list

# Create .env with random passwords and a JWT secret (keeps an existing .env)
env:
    #!/usr/bin/env sh
    set -eu
    if [ -f .env ]; then echo ".env already exists; leaving it unchanged"; exit 0; fi
    sed -e "s|^MYSQL_ROOT_PASSWORD=.*|MYSQL_ROOT_PASSWORD=$(openssl rand -hex 16)|" \
        -e "s|^MYSQL_PASSWORD=.*|MYSQL_PASSWORD=$(openssl rand -hex 16)|" \
        -e "s|^JWT_SECRET=.*|JWT_SECRET=$(openssl rand -base64 32)|" \
        .env.example > .env
    echo "Created .env"

# Build the images and start the API, MySQL, and Redis
up: env
    docker compose up -d --build --wait
    @echo "Image: {{image}}"
    @echo "API: http://localhost:8080   Health: http://localhost:8081/actuator/health"

# Stop the stack (data is kept)
down:
    docker compose down

# Stop the stack and delete the database volume
reset:
    docker compose down -v

# Follow the API logs
logs:
    docker compose logs -f app

# Show the containers and their health
ps:
    docker compose ps

# Start only MySQL and Redis, for running the API from the IDE or `just run`
deps: env
    docker compose up -d --wait mysql redis

# Run the API locally against the containers from `just deps` (needs Java 25)
run: deps
    {{mvn}} spring-boot:run

# Run all tests; Testcontainers starts MySQL and Redis (needs Java 25 and Docker)
test:
    {{mvn}} -B verify

# Run all tests inside a Java 25 container (needs only Docker)
test-docker:
    docker run --rm --network host \
        -v /var/run/docker.sock:/var/run/docker.sock \
        -v "$PWD":/app -v url-shortener-m2:/root/.m2 -w /app \
        maven:3.9-eclipse-temurin-25 mvn -B verify

# Build the API image
build:
    docker build -t {{image}} .

# Open a MySQL shell in the running database container
db:
    docker compose exec mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"'

# Create the Kubernetes secret from .env
k8s-secret: env
    #!/usr/bin/env sh
    set -eu
    . ./.env
    kubectl create secret generic url-shortener-secrets \
        --from-literal=mysql-root-password="$MYSQL_ROOT_PASSWORD" \
        --from-literal=db-name="$MYSQL_DATABASE" \
        --from-literal=db-username="$MYSQL_USER" \
        --from-literal=db-password="$MYSQL_PASSWORD" \
        --from-literal=jwt-secret="$JWT_SECRET" \
        --dry-run=client -o yaml | kubectl apply -f -

# Deploy MySQL, Redis, and the API (tagged with the current commit) to the current Kubernetes context
k8s-up: build k8s-secret
    kubectl apply -f k8s/mysql-pvc.yaml -f k8s/mysql-deploy.yaml -f k8s/mysql-svc.yaml -f k8s/redis.yaml
    sed "s|url-shortener-sb:IMAGE_TAG|{{image}}|" k8s/app.yaml | kubectl apply -f -

# Remove the deployment from Kubernetes (the MySQL volume is kept)
k8s-down:
    kubectl delete -f k8s/ --ignore-not-found
