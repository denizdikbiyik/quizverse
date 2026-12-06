#!/usr/bin/env bash
# QuizVerse -> local Kubernetes (kind). Free tools only: Docker, kind, kubectl.
#   macOS:  brew install kind kubectl
# Usage (from the repo root):  make k8s-up      or   bash k8s/deploy-kind.sh
#         clean up:            make k8s-down    or   kind delete cluster --name quizverse
set -euo pipefail
cd "$(dirname "$0")/.."

CLUSTER=quizverse
NS=quizverse
SERVICES="api-gateway user-service quiz-catalog-service discovery-service attempt-service wallet-service payment-service leaderboard-service engagement-service audit-service notification-service"

need() { command -v "$1" >/dev/null || { echo "!! '$1' bulunamadi. Kurulum: brew install $2"; exit 1; }; }
need docker docker
need kind kind
need kubectl kubectl

if docker compose ps -q api-gateway 2>/dev/null | grep -q .; then
  echo "!! docker compose calisiyor ve 8080/8180/9000 portlarini kullaniyor. Once: make down"
  exit 1
fi

echo "==> 1/6 Imajlar derleniyor (docker compose build)"
DOCKER_BUILDKIT=1 docker compose build $SERVICES

echo "==> 2/6 kind kumesi"
if ! kind get clusters | grep -qx "$CLUSTER"; then
  kind create cluster --config k8s/kind-config.yaml
fi
kubectl config use-context "kind-$CLUSTER" >/dev/null

echo "==> 3/6 Imajlar kume dugumune yukleniyor (registry gerekmez)"
for s in $SERVICES; do kind load docker-image "quizverse/$s:local" --name "$CLUSTER"; done

echo "==> 4/6 Namespace, config, secret ve dosyadan ConfigMap'ler"
kubectl apply -f k8s/00-namespace.yaml -f k8s/01-config.yaml
kubectl -n "$NS" create configmap keycloak-realm --from-file=quizverse-realm.json=infra/keycloak/quizverse-realm.json \
  --dry-run=client -o yaml | kubectl apply -f -
kubectl -n "$NS" create configmap postgres-init-script --from-file=init.sh=infra/postgres/init.sh \
  --dry-run=client -o yaml | kubectl apply -f -

echo "==> 5/6 Altyapi + uygulama manifestleri"
# Jobs are immutable: re-create them on every deploy (they are idempotent)
kubectl -n "$NS" delete job postgres-init kafka-init --ignore-not-found
kubectl apply -f k8s/10-data.yaml -f k8s/20-messaging.yaml -f k8s/30-platform.yaml -f k8s/40-services.yaml
kubectl apply -f k8s/50-autoscaling.yaml

# metrics-server (for the HPAs); kind needs --kubelet-insecure-tls. Optional: failures do not stop the deploy.
if ! kubectl -n kube-system get deploy metrics-server >/dev/null 2>&1; then
  kubectl apply -f https://github.com/kubernetes-sigs/metrics-server/releases/latest/download/components.yaml \
    && kubectl -n kube-system patch deploy metrics-server --type=json \
       -p='[{"op":"add","path":"/spec/template/spec/containers/0/args/-","value":"--kubelet-insecure-tls"}]' \
    || echo "   (metrics-server kurulamadi, HPA 'unknown' gosterir; uygulama etkilenmez)"
fi

echo "==> 6/6 Pod'lar hazir olana kadar bekleniyor (ilk seferde 5-10 dk surebilir)"
kubectl -n "$NS" rollout status statefulset/postgres --timeout=300s
kubectl -n "$NS" rollout status deploy/keycloak --timeout=600s
for s in $SERVICES; do kubectl -n "$NS" rollout status "deploy/$s" --timeout=600s; done

cat <<MSG

QuizVerse Kubernetes uzerinde calisiyor:
  API gateway   http://localhost:8080      (NodePort 30080)
  Keycloak      http://localhost:8180      (NodePort 30180)
  Media (MinIO) http://localhost:9000      (NodePort 30900)
Uygulamalar ayni adresleri kullandigi icin degisiklik gerekmez:  make app  /  make admin

Faydali komutlar:
  kubectl -n $NS get pods,svc,hpa
  kubectl -n $NS logs deploy/attempt-service -f
  kubectl -n $NS scale deploy/wallet-service --replicas=2
  kubectl -n $NS port-forward svc/jaeger 16686:16686      # tracing arayuzu
  kubectl -n $NS port-forward svc/mailpit 8025:8025       # e-postalar
MSG
