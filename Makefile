# =============================================================
# Makefile — Developer command centre
# =============================================================
# All commands are run from the repository root.
#
# Usage:
#   make help         show this help
#   make dev          start local infrastructure (Postgres)
#   make stop         stop local infrastructure
#   make backend      run backend dev server
#   make frontend     run frontend dev server
#   make test         run all tests (backend + frontend)
#   make build        build production images
#   make full-up      run all services in Docker
#   make full-down    stop all services
#   make db-shell     open psql inside the running Postgres container
#   make logs         follow all container logs
#   make clean        remove all containers, volumes, built artifacts
# =============================================================

# Shell settings
SHELL := /bin/bash
.ONESHELL:

# Detect OS for platform-specific behaviour
UNAME := $(shell uname -s)

# Colour helpers
BOLD  := \033[1m
GREEN := \033[0;32m
CYAN  := \033[0;36m
RESET := \033[0m

# BuildKit enables --mount=type=cache in Dockerfiles
export DOCKER_BUILDKIT=1
export COMPOSE_DOCKER_CLI_BUILD=1

.DEFAULT_GOAL := help

# ── Help ─────────────────────────────────────────────────────
.PHONY: help
help:
	@echo ""
	@printf "$(BOLD)Live Algo Trading Platform$(RESET)\n"
	@echo ""
	@printf "$(CYAN)Infrastructure:$(RESET)\n"
	@printf "  $(GREEN)make dev$(RESET)          Start PostgreSQL (local dev)\n"
	@printf "  $(GREEN)make stop$(RESET)         Stop PostgreSQL\n"
	@printf "  $(GREEN)make status$(RESET)       Show container status\n"
	@printf "  $(GREEN)make db-shell$(RESET)     Open psql shell in Postgres container\n"
	@printf "  $(GREEN)make logs$(RESET)         Follow all container logs\n"
	@printf "  $(GREEN)make pgadmin$(RESET)      Start pgAdmin UI (localhost:5050)\n"
	@echo ""
	@printf "$(CYAN)Development:$(RESET)\n"
	@printf "  $(GREEN)make backend$(RESET)      Run Spring Boot dev server (localhost:8080)\n"
	@printf "  $(GREEN)make frontend$(RESET)     Run Vite dev server (localhost:5173)\n"
	@printf "  $(GREEN)make install$(RESET)      Install frontend npm dependencies\n"
	@echo ""
	@printf "$(CYAN)Testing:$(RESET)\n"
	@printf "  $(GREEN)make test$(RESET)         Run all tests (backend + frontend)\n"
	@printf "  $(GREEN)make test-backend$(RESET) Run backend tests only\n"
	@printf "  $(GREEN)make test-frontend$(RESET)Run frontend tests only\n"
	@printf "  $(GREEN)make test-it$(RESET)      Run backend integration tests only\n"
	@echo ""
	@printf "$(CYAN)Build & Deploy:$(RESET)\n"
	@printf "  $(GREEN)make build$(RESET)        Build all Docker images\n"
	@printf "  $(GREEN)make full-up$(RESET)      Start all services in Docker (staging mode)\n"
	@printf "  $(GREEN)make full-down$(RESET)    Stop all services in Docker\n"
	@echo ""
	@printf "$(CYAN)Maintenance:$(RESET)\n"
	@printf "  $(GREEN)make clean$(RESET)            Remove containers, volumes, build artifacts\n"
	@printf "  $(GREEN)make lint$(RESET)             Lint frontend TypeScript\n"
	@printf "  $(GREEN)make type-check$(RESET)       TypeScript type check\n"
	@printf "  $(GREEN)make install-kite-sdk$(RESET) Install Kite Connect SDK into local Maven repo\n"
	@echo ""

# ── Infrastructure ────────────────────────────────────────────
.PHONY: dev
dev:
	@printf "$(CYAN)==> Starting PostgreSQL...$(RESET)\n"
	docker compose up -d
	@printf "$(CYAN)==> Waiting for healthy status...$(RESET)\n"
	@until docker compose exec -T postgres pg_isready -U trading_user -d trading_db > /dev/null 2>&1; do \
		sleep 1; printf "."; \
	done
	@echo ""
	@printf "$(GREEN)✓ PostgreSQL ready at localhost:5432$(RESET)\n"
	@echo ""
	@printf "  Backend:  $(BOLD)make backend$(RESET)\n"
	@printf "  Frontend: $(BOLD)make frontend$(RESET)\n"
	@echo ""

.PHONY: stop
stop:
	@printf "$(CYAN)==> Stopping containers...$(RESET)\n"
	docker compose down
	@printf "$(GREEN)✓ Stopped.$(RESET)\n"

.PHONY: status
status:
	docker compose ps

.PHONY: db-shell
db-shell:
	docker compose exec postgres psql -U trading_user -d trading_db

.PHONY: logs
logs:
	docker compose logs -f

.PHONY: pgadmin
pgadmin:
	docker compose --profile tools up -d pgadmin
	@printf "$(GREEN)✓ pgAdmin available at http://localhost:5050$(RESET)\n"
	@printf "  Login: admin@trading.local / admin\n"

# ── Development Servers ───────────────────────────────────────
.PHONY: backend
backend:
	@printf "$(CYAN)==> Starting Spring Boot dev server...$(RESET)\n"
	cd backend && ./mvnw spring-boot:run

.PHONY: frontend
frontend:
	@printf "$(CYAN)==> Starting Vite dev server...$(RESET)\n"
	cd frontend && npm run dev

.PHONY: install
install:
	@printf "$(CYAN)==> Installing frontend dependencies...$(RESET)\n"
	cd frontend && npm install

# ── Testing ───────────────────────────────────────────────────
.PHONY: test
test: test-backend test-frontend

.PHONY: test-backend
test-backend:
	@printf "$(CYAN)==> Running backend tests (unit + integration)...$(RESET)\n"
	cd backend && ./mvnw verify -B --no-transfer-progress

.PHONY: test-it
test-it:
	@printf "$(CYAN)==> Running backend integration tests only...$(RESET)\n"
	cd backend && ./mvnw failsafe:integration-test failsafe:verify -B --no-transfer-progress

.PHONY: test-frontend
test-frontend:
	@printf "$(CYAN)==> Running frontend tests...$(RESET)\n"
	cd frontend && npm test -- --run

.PHONY: lint
lint:
	cd frontend && npm run lint

.PHONY: type-check
type-check:
	cd frontend && npm run type-check

# ── Build & Deploy ────────────────────────────────────────────
.PHONY: build
build:
	@printf "$(CYAN)==> Building backend image...$(RESET)\n"
	docker build -t trading-backend:local ./backend
	@printf "$(CYAN)==> Building frontend image...$(RESET)\n"
	docker build -t trading-frontend:local ./frontend
	@printf "$(GREEN)✓ Images built.$(RESET)\n"

.PHONY: full-up
full-up:
	@printf "$(CYAN)==> Starting all services in Docker...$(RESET)\n"
	docker compose -f docker-compose.full.yml up --build -d
	@printf "$(GREEN)✓ All services starting. Run 'make logs' to follow.$(RESET)\n"
	@printf "  Backend:  http://localhost:8080/api/actuator/health\n"
	@printf "  Frontend: http://localhost:3000\n"

.PHONY: full-down
full-down:
	docker compose -f docker-compose.full.yml down

# ── Maintenance ───────────────────────────────────────────────
.PHONY: install-kite-sdk
install-kite-sdk:
	@printf "$(CYAN)==> Installing Kite Connect Java SDK into local Maven repository...$(RESET)\n"
	@KITE_JAR="/tmp/kiteconnect-4.0.0.jar"; \
	curl -fsSLo "$$KITE_JAR" \
	  "https://github.com/zerodha/javakiteconnect/releases/download/v4.0.0/kiteconnect.jar" && \
	mvn install:install-file \
	  -Dfile="$$KITE_JAR" \
	  -DgroupId=com.zerodhatech.kiteconnect \
	  -DartifactId=kiteconnect \
	  -Dversion=4.0.0 \
	  -Dpackaging=jar \
	  -q && \
	printf "$(GREEN)✓ Kite SDK 4.0.0 installed to local Maven repository.$(RESET)\n"

.PHONY: clean
clean:
	@printf "$(CYAN)==> Stopping and removing all containers + volumes...$(RESET)\n"
	docker compose down -v || true
	docker compose -f docker-compose.full.yml down -v || true
	@printf "$(CYAN)==> Cleaning backend build...$(RESET)\n"
	cd backend && ./mvnw clean || true
	@printf "$(CYAN)==> Cleaning frontend build...$(RESET)\n"
	cd frontend && rm -rf dist node_modules/.vite || true
	@printf "$(GREEN)✓ Clean.$(RESET)\n"
