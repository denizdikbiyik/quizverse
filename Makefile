.PHONY: help env up up-all tools down clean logs ps build test app admin k8s-up k8s-down k8s-status test-unit test-api test-perf test-mutation test-all

# Maven: the local "mvn" if installed, otherwise Maven in Docker (nothing to install).
# Force Docker with: make test-unit MVN_DOCKER=1
MAVEN_IMAGE := maven:3.9-eclipse-temurin-21
MVN_IN_DOCKER := docker run --rm -v "$(CURDIR)":/src -v qv-m2:/root/.m2 -w /src $(MAVEN_IMAGE) mvn
ifeq ($(MVN_DOCKER),1)
MVN := $(MVN_IN_DOCKER)
else
MVN := $(shell command -v mvn >/dev/null 2>&1 && echo mvn || echo '$(MVN_IN_DOCKER)')
endif

help:
	@echo "make env      -> .env dosyasini olusturur (ilk sefer)"
	@echo "make up       -> cekirdek sistemi baslatir (uygulama + veri + mesajlasma + Keycloak + Jaeger)"
	@echo "make up-all   -> + gozlemlenebilirlik (Kibana, Fluent Bit, Prometheus, Grafana, Kafka UI)"
	@echo "make tools    -> + Mongo Express, pgAdmin"
	@echo "make ps / logs / down / clean"
	@echo "make app      -> kullanici uygulamasi (Expo, web + mobil)"
	@echo "make admin    -> admin paneli (Vite)"
	@echo "make test     -> backend birim + entegrasyon testleri"
	@echo "make test-unit  -> tum birim testleri (Java + mimari kurallar + bildirim + uygulama sozlugu)"
	@echo "make test-api   -> calisan sisteme karsi API / sistem testleri (once make up)"
	@echo "make test-perf  -> k6 performans testi (Docker icinde, kurulum gerekmez)"
	@echo "make test-mutation -> mutasyon testi (PIT) ornegi: wallet + payment"
	@echo "make k8s-up   -> ayni sistemi kind (yerel Kubernetes) uzerinde calistirir (once make down)"
	@echo "make k8s-down -> kind kumesini siler"

env:
	@test -f .env || cp .env.example .env
	@echo ".env hazir"

up: env
	DOCKER_BUILDKIT=1 docker compose up -d --build

up-all: env
	DOCKER_BUILDKIT=1 docker compose --profile obs up -d --build

tools:
	docker compose --profile tools up -d

ps:
	docker compose ps

logs:
	docker compose logs -f --tail=100

down:
	docker compose --profile obs --profile tools down

clean:
	docker compose --profile obs --profile tools down -v

build:
	$(MVN) -B -q package -DskipTests

test:
	$(MVN) -B verify

app:
	cd apps/quiz-app && (test -f .env || cp .env.example .env) && npm run setup && npx expo start

admin:
	cd apps/admin-panel && (test -f .env || cp .env.example .env) && npm install && npm run dev

k8s-up:
	bash k8s/deploy-kind.sh

k8s-status:
	kubectl -n quizverse get pods,svc,hpa

k8s-down:
	kind delete cluster --name quizverse

# ------------------------------------------------------------------ tests
# Java tests use the local Maven if installed, otherwise Maven in Docker (see MVN above).
test-unit:
	@echo "Maven: $(firstword $(MVN))"
	$(MVN) -B test
	cd services/notification-service && npm install --no-audit --no-fund && npm test
	cd apps/quiz-app && npm run test:unit

test-api:
	node --test tests/api/*.test.mjs

test-perf:
	docker run --rm -i --network quizverse_default -v "$$PWD/tests/perf:/out" -e OUT_DIR=/out \
	  -e KC_ADMIN_PASSWORD="$$(grep -E '^KEYCLOAK_ADMIN_PASSWORD=' .env | cut -d= -f2-)" \
	  -e API_URL=http://api-gateway:8080 -e KC_URL=http://keycloak:8080 grafana/k6 run - < tests/perf/load.js

test-mutation:
	$(MVN) -B -pl services/wallet-service,services/payment-service -am test-compile org.pitest:pitest-maven:mutationCoverage
	@echo "Rapor: services/*/target/pit-reports/index.html"

test-all: test-unit test-api
