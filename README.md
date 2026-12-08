# QuizVerse

QuizVerse, kredi ile süreli quiz çözülen bir mikroservis uygulamasıdır (BLM5126 İleri Yazılım Mimarisi dönem projesi).
Sistem **10 iş servisi ve 1 API geçidinden** oluşur: Java 21 / Spring Boot 3.4 ve NestJS. Kafka, RabbitMQ, PostgreSQL, MongoDB, Redis,
Elasticsearch, Keycloak, MinIO, Jaeger, Prometheus/Grafana ve Fluent Bit/Kibana kullanır. Önyüzde Expo (web + iOS + Android) kullanıcı
uygulaması ve React yönetim paneli vardır. Ayrıntılı açıklama **mimari raporda** ve **test raporunda**dır.

---

## 1. Gereksinimler

| Araç | Not |
| --- | --- |
| **Docker Desktop** (Mac / Windows) veya Docker Engine + Compose v2 (Linux) | Settings → Resources → **en az 8 GB RAM**; gözlemlenebilirlik araçlarıyla birlikte 10-12 GB önerilir |
| **Node.js 20+** ve npm | Yalnızca yönetim paneli ve kullanıcı uygulaması için |
| **Git** | Depoyu indirmek için |
| **make** | Mac ve Linux’ta hazır gelir. Windows’ta WSL 2 içinde çalıştırın ya da aşağıdaki “make olmadan” komutlarını kullanın |

Java, Maven, k6 veya veritabanı kurmak **gerekmez**; hepsi Docker içinde çalışır.

## 2. Hızlı başlangıç (5 adım)

```bash
git clone https://github.com/denizdikbiyik/quizverse.git
cd quizverse
make up
make ps
```

`make up` `.env` dosyasını oluşturur, bütün servisleri derler ve başlatır (ilk sefer 5-10 dk). `make ps` ile bütün konteynerler
“healthy” olana kadar bekleyin (2-3 dk; Keycloak en son hazır olur).

Sonra **iki ayrı terminalde** birer komut:

```bash
make admin
```

```bash
make app
```

Yönetim paneli http://localhost:5173 adresinde açılır (admin / Admin123!). Kullanıcı uygulaması açılınca terminalde `w` tuşuna basın:
http://localhost:8081.

> Kod bloklarındaki komutları satır satır kopyalayın. macOS’un varsayılan kabuğu zsh, satır sonundaki `#` açıklamalarını komut sanır;
> bu yüzden bloklarda açıklama yoktur.

**Giriş bilgileri**

| Kim | Kullanıcı / şifre |
| --- | --- |
| Demo oyuncular | `ayse`, `mehmet`, `deniz` / `Demo1234!` (kayıt ekranından yeni kullanıcı da açılabilir; yeni kullanıcı 3 kredi ile başlar) |
| Yönetici | `admin` / `Admin123!` |
| Test kartları | `4242 4242 4242 4242` başarılı · `4000 0000 0000 0002` reddedilir · `4000 0000 0000 9995` yetersiz bakiye (son kullanma tarihi ileri bir tarih, CVC herhangi 3 hane) |

### make olmadan (Windows PowerShell veya make bulunmayan sistemler)

| make | Karşılığı |
| --- | --- |
| `make up` | `copy .env.example .env` (Mac/Linux: `cp`), sonra `docker compose up -d --build` |
| `make up-all` | `docker compose --profile obs up -d --build` |
| `make tools` | `docker compose --profile tools up -d` |
| `make ps` | `docker compose ps` |
| `make admin` | `cd apps/admin-panel` → `.env.example` dosyasını `.env` olarak kopyala → `npm install` → `npm run dev` |
| `make app` | `cd apps/quiz-app` → `.env.example` dosyasını `.env` olarak kopyala → `npm run setup` → `npx expo start --web` |
| `make down` | `docker compose --profile obs --profile tools down` |

## 3. Bütün bileşenleri açma

| Komut | Açılanlar |
| --- | --- |
| `make up` | Çekirdek: 11 servis, PostgreSQL, MongoDB, Redis, Elasticsearch, MinIO, Kafka, RabbitMQ, Keycloak, Mailpit, Jaeger (~6-7 GB RAM) |
| `make up-all` | `make up` + Kibana, Grafana, Prometheus, Kafka UI, Fluent Bit (+~2 GB RAM). Kibana görünümleri ve Grafana panosu otomatik hazırlanır |
| `make tools` | Mongo Express, pgAdmin (sistem açıkken ayrıca) |

Veritabanları, Kafka topic’leri, Keycloak realm’i, demo kullanıcılar ve örnek quizler ilk açılışta **otomatik** kurulur.

## 4. Arayüzler ve girişler

Şifreler kök dizindeki `.env` dosyasındadır (`grep PASSWORD .env`).

| Arayüz | Adres | Giriş | Açan komut |
| --- | --- | --- | --- |
| Kullanıcı uygulaması | http://localhost:8081 | demo oyuncular | `make app` |
| Yönetim paneli | http://localhost:5173 | admin / Admin123! | `make admin` |
| API geçidi + Swagger UI (bütün servisler) | http://localhost:8080/swagger-ui.html | — | `make up` |
| Keycloak yönetim konsolu | http://localhost:8180 | admin / `KEYCLOAK_ADMIN_PASSWORD` | `make up` |
| Jaeger (dağıtık izleme) | http://localhost:16686 | — | `make up` |
| RabbitMQ yönetimi | http://localhost:15672 | quizverse / `RABBIT_PASSWORD` | `make up` |
| Mailpit (gönderilen e-postalar) | http://localhost:8025 | — | `make up` |
| MinIO konsolu (medya) | http://localhost:9001 | minio / `MINIO_PASSWORD` | `make up` |
| Elasticsearch | http://localhost:9200 | — | `make up` |
| Kafka UI | http://localhost:8090 | — | `make up-all` |
| Kibana (loglar, audit olayları) | http://localhost:5601 | — | `make up-all` |
| Grafana | http://localhost:3001 | admin / `GRAFANA_PASSWORD` | `make up-all` |
| Prometheus | http://localhost:9090 | — | `make up-all` |
| Mongo Express | http://localhost:8091 | admin / `MONGO_PASSWORD` | `make tools` |
| pgAdmin | http://localhost:5050 | admin@quizverse.dev / `POSTGRES_PASSWORD` | `make tools` |

pgAdmin’de sunucu bir kez eklenir: host `postgres`, port `5432`, kullanıcı `postgres`, şifre `POSTGRES_PASSWORD`.
Yönetim panelindeki **Araçlar** sayfası bu arayüzlerin hepsine bağlantı verir.

## 5. Testler

| Komut | Ne yapar | Ön koşul |
| --- | --- | --- |
| `make test-unit` | 155 Java birim testi + 49 ArchUnit mimari kuralı + bildirim servisi (Jest) + uygulama sözlüğü (node:test) | Docker, Node |
| `make test-api` | Çalışan sisteme karşı 10 senaryo / 39 kontrol (saga, ödeme, güvenlik …); her koşuda yeni kullanıcı açar | `make up` |
| `make test-perf` | k6 yük testi: 1 → 10 → 50 eşzamanlı kullanıcı (~4 dk); eşikler p95 < 500 ms, hata < %1 | `make up` |
| `make test-mutation` | PIT mutasyon testi (wallet + payment); rapor `services/*/target/pit-reports/index.html` | Docker |

Bilgisayarda `mvn` yoksa Makefile Maven’ı otomatik olarak Docker içinde çalıştırır. GitHub’a gönderilen her commit’te CI bütün testleri
temiz bir makinede koşturur (Actions → CI/CD).

## 6. Durdurma ve sıfırlama

| Komut | Ne yapar |
| --- | --- |
| `make down` | Her şeyi durdurur, veriler korunur |
| `make clean && make up` | Bütün verileri silip sıfırdan kurar |
| `make logs` | Bütün loglar; tek servis için `docker compose logs <servis>` |

## 7. Kubernetes (isteğe bağlı)

Aynı imajlar yerel bir kind kümesinde de çalışır (ücretsiz: Docker + kind + kubectl).

```bash
brew install kind kubectl
make down
make k8s-up
make k8s-status
```

`brew` Mac içindir; diğer sistemlerde kind ve kubectl kendi kurulum sayfalarından kurulur. `make down` gerekir çünkü Kubernetes aynı
portları kullanır. `make k8s-up` imajları derler ve kümeyi kurar (ilk sefer 10-15 dk), `make k8s-status` pod, servis ve HPA durumunu
gösterir. Bitince `make k8s-down` ile küme silinir.

Manifestler `k8s/` klasöründedir: StatefulSet + PVC (veri katmanı), Deployment + probe + kaynak limitleri, Job (kurulum), HPA, PodDisruptionBudget.

## 8. Gerçek telefonda (isteğe bağlı)

Telefon ve bilgisayar aynı Wi-Fi ağında olmalıdır. Kök `.env` dosyasında `PUBLIC_HOST=<bilgisayarın IP adresi>` yapıp `make up`’ı tekrar
çalıştırın, `apps/quiz-app/.env` dosyasındaki iki adreste de aynı IP’yi yazın, `make app` ile başlatıp QR kodu Expo Go ile okutun.

## 9. Mimari özet

| Servis | Sorumluluk | Veri |
| --- | --- | --- |
| api-gateway | Tek giriş noktası; JWT doğrulama, rate limit, circuit breaker, CORS, birleşik Swagger | Redis |
| user-service | Profil, ilgi alanları, ilk girişte profil oluşturma, yasaklama | PostgreSQL |
| quiz-catalog-service | Kategoriler, 13 soru tipinde quiz CRUD, medya, yayınlama | MongoDB, MinIO, Redis |
| discovery-service | Arama, filtre, “Senin için” önerileri (CQRS okuma modeli) | Elasticsearch |
| attempt-service | Süreli deneme, puanlama, StartAttempt saga orkestratörü | PostgreSQL, RabbitMQ |
| wallet-service | Kredi defteri (yalnızca eklenen) ve bakiye | PostgreSQL |
| payment-service | Kredi paketleri, idempotent ödeme, HMAC webhook | PostgreSQL |
| leaderboard-service | Quiz bazlı haftalık sıralama, ilk 3’e 3/2/1 kredi | Redis, PostgreSQL |
| engagement-service | Seri, 12 rozet, quiz puanlama, soru bildirme | PostgreSQL |
| notification-service (NestJS) | WebSocket bildirimleri, anlık aktif kullanıcı, e-posta kuyruğu | MongoDB, Redis, RabbitMQ |
| audit-service | Her olayın denetim kaydı, yönetim paneli olay ve hata ekranları | Elasticsearch |

Servisler birbirini senkron çağırmaz; durum değişiklikleri Kafka olaylarıyla yayılır (transactional outbox + idempotent tüketici).

## 10. Sık karşılaşılan sorunlar

- **`port is already allocated`:** Aynı portu kullanan başka bir program var (ör. yerel PostgreSQL). `docker-compose.yml` dosyasında ilgili `ports:` satırının sol tarafındaki sayıyı değiştirin.
- **Bir servis “unhealthy” kalıyor:** `docker compose logs <servis>` ile bakın, `docker compose restart <servis>` ile yeniden başlatın.
- **Giriş sayfası açılmıyor:** Keycloak’ın açılması 1-2 dakika sürer; `make ps` ile keycloak’ın “healthy” olmasını bekleyin.
- **401 hatası:** `PUBLIC_HOST` değiştiyse çıkış yapıp tekrar giriş yapın.
- **Bellek yetmiyor:** Önce yalnızca `make up` ile çekirdek sistemi açın; Docker Desktop’ta RAM’i artırın.
- **`make: No rule to make target`:** İçinde `Makefile` olan `quizverse` klasöründe olduğunuzdan emin olun.
