# QuizVerse on Kubernetes (kind)

`make k8s-up` (or `bash k8s/deploy-kind.sh`) builds the images with Docker Compose, creates a local
[kind](https://kind.sigs.k8s.io) cluster, loads the images into it and applies the manifests below.
All tools are free. Stop Docker Compose first (`make down`): both use host ports 8080 / 8180 / 9000.

| File | Contents |
| --- | --- |
| `kind-config.yaml` | One-node cluster; host ports 8080 → gateway, 8180 → Keycloak, 9000 → MinIO (NodePorts 30080/30180/30900) |
| `00-namespace.yaml` | `quizverse` namespace |
| `01-config.yaml` | `qv-config` ConfigMap (shared settings) and `qv-secrets` Secret (dev passwords only) |
| `10-data.yaml` | PostgreSQL, MongoDB, Redis, Elasticsearch, MinIO as StatefulSets with PVCs; `postgres-init` Job (database per service) |
| `20-messaging.yaml` | Kafka (KRaft) and RabbitMQ StatefulSets; `kafka-init` Job (topics) |
| `30-platform.yaml` | Keycloak (realm imported from a ConfigMap), Mailpit, Jaeger |
| `40-services.yaml` | 11 application Deployments + Services: init containers wait for dependencies, startup/liveness/readiness probes on Spring Boot Actuator, resource requests/limits, non-root, rolling updates without downtime |
| `50-autoscaling.yaml` | HPA for api-gateway (2-4) and attempt-service (2-3, bounded by the 3 Kafka partitions), PodDisruptionBudgets |

The deploy script creates two ConfigMaps from repository files so there is one source of truth:
`keycloak-realm` (infra/keycloak/quizverse-realm.json) and `postgres-init-script` (infra/postgres/init.sh).

## Useful commands

```bash
kubectl -n quizverse get pods -w                       # watch start-up (init containers first)
kubectl -n quizverse logs deploy/engagement-service -f
kubectl -n quizverse scale deploy/wallet-service --replicas=2
kubectl -n quizverse rollout restart deploy/attempt-service   # zero-downtime restart (maxUnavailable 0)
kubectl -n quizverse delete pod -l app=wallet-service         # self-healing demo: a new pod replaces it
kubectl -n quizverse port-forward svc/jaeger 16686:16686
kubectl -n quizverse port-forward svc/rabbitmq 15672:15672
```

## Scope (what is dev-only)

- Secrets are plain `stringData` for the demo. Production: Sealed Secrets or External Secrets Operator with a vault.
- Data stores run as single-replica StatefulSets. Production: managed services or operators (CloudNativePG, Strimzi, ECK).
- notification-service stays at 1 replica: Socket.IO would need sticky sessions plus the Redis adapter to scale out.
- The observability profile (ELK, Prometheus, Grafana) is not included here; pods carry `prometheus.io/*` annotations for a Prometheus Operator / kube-prometheus-stack setup.
