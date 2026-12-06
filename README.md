# QuizVerse

QuizVerse, kredi ile quiz çözülen bir mikroservis uygulamasıdır. BLM5126 İleri Yazılım Mimarisi dönem projesi olarak hazırlandı.
Sistem 10 iş servisi ve 1 API geçidinden oluşur. Java 21 / Spring Boot 3.4 ve NestJS ile yazıldı. Kafka, RabbitMQ, PostgreSQL, MongoDB, Redis, Elasticsearch,
Keycloak, MinIO, ELK, Prometheus/Grafana ve Jaeger kullanır. Önyüzde Expo (web + iOS + Android) ve React admin paneli vardır.

## Gereksinimler (Mac M2)

| Araç | Kurulum |
| --- | --- |
| Docker Desktop (veya OrbStack) | Ayarlar → Resources → **en az 8 GB RAM** (gözlemlenebilirlik dahil her şey için 10-12 GB önerilir) |
| Node.js 20+ | `brew install node` |
| (opsiyonel) Java 21 + Maven | gerekmez; testler Maven yoksa Docker içinde çalışır |
| Telefonda | App Store / Play Store'dan **Expo Go** |

## 1. Backend'i başlat

```bash
make env        # .env dosyasını oluşturur (şifreleri değiştirebilirsin)
make up         # çekirdek sistem: ilk derleme 5-10 dk sürer
make ps         # hepsi "healthy" olana kadar bekle (~2-3 dk)
```

Gözlemlenebilirlik araçlarını da (Kibana, Fluent Bit, Prometheus, Grafana, Kafka UI) açmak için: `make up-all`.

## 2. Admin paneli

```bash
cd apps/admin-panel && cp .env.example .env && npm install && npm run dev
```
http://localhost:5173 adresine git. Giriş: **admin / Admin123!**

## 3. Kullanıcı uygulaması (web + mobil)

```bash
cd apps/quiz-app && cp .env.example .env
npm run setup        # Expo SDK'ya uyumlu paket sürümlerini kurar (ilk sefer)
npx expo start       # w = web, QR kodu = telefonda Expo Go
```
Demo kullanıcılar: **deniz / ayse / mehmet**, şifre **Demo1234!**. Kayıt ekranından yeni kullanıcı da açabilirsin. Yeni kullanıcı 3 hediye kredi ile başlar.

**Gerçek telefonda test:** Telefon ve Mac aynı Wi-Fi ağında olmalı.
1. Mac'in IP adresini öğren: `ipconfig getifaddr en0`
2. Kök dizindeki `.env` dosyasında `PUBLIC_HOST=<IP>` yap ve `make up` komutunu tekrar çalıştır.
3. `apps/quiz-app/.env` dosyasında iki adresi de bu IP ile değiştir.
4. `npx expo start` ile başlat ve QR kodu okut.

Test kartı: **4242 4242 4242 4242** ile ödeme başarılı olur. **4000 0000 0000 0002** ile ödeme reddedilir.

## Uygulama özellikleri (kısa)

- **Dil:** Uygulama Türkçe ve İngilizce. Profil → Dil ile değiştirilir, seçim cihazda saklanır. Keycloak giriş sayfası da aynı dilde açılır (`ui_locales`).
- **Seri ve rozetler:** Her gün en az bir quiz bitirince seri artar (Europe/Istanbul günü). İlk quiz, 3/5 quiz, tam puan, hızlı bitirme, 3/7 günlük seri, podyum, şampiyon, destekçi (ödeme), eleştirmen (3 puanlama), gözcü (kabul edilen bildirim) rozetleri vardır. Yeni rozet anlık bildirim olarak gelir.
- **Puanlama:** Sadece çözdüğün quizi 1-5 yıldız ve yorumla puanlayabilirsin. Ortalama, Keşfet'teki "En iyi puanlı" sıralamasına yansır.
- **Soruyu bildir:** Quiz sırasında ya da sonuç ekranında her sorunun altında. Admin panelinde **Geri bildirim** sayfasında kabul/red edilir, kullanıcı bildirim alır.
- **Ses ve video soruları:** Örnek "Ses ve Görüntü" quizinde ses (WAV) ve video (MP4) soruları vardır. Medya MinIO'dan gelir.

## Testler

| Komut | Ne yapar | Gerekenler |
| --- | --- | --- |
| `make test-unit` | Java birim testleri + ArchUnit mimari kuralları + bildirim servisi (Jest) + uygulama sözlüğü (node:test) | Docker + Node (Maven kuruluysa onu, değilse Docker içindeki Maven'ı kullanır) |
| `make test-api` | Çalışan sisteme karşı 9 senaryoluk API/sistem testi (her koşuda yeni kullanıcılar açar) | `make up` ile sistem açık olmalı |
| `make test-perf` | k6 yük testi: 1 → 10 → 50 eşzamanlı kullanıcı, eşikler p95 < 500 ms ve hata < %1 | Sadece Docker |
| `make test-mutation` | PIT mutasyon testi (wallet + payment), rapor `target/pit-reports` | Docker (veya yerel Maven) |

Java ve Maven kurmak gerekmez: bilgisayarda `mvn` yoksa Makefile testleri otomatik olarak Docker içindeki Maven ile çalıştırır (ilk sefer bağımlılıkları indirir, sonraki koşular `qv-m2` önbelleğini kullanır). Yerel Maven varken Docker'ı zorlamak için: `make test-unit MVN_DOCKER=1`.

GitHub'a gönderilen her commit'te CI birim testlerini çalıştırır; `main` dalında ayrıca tüm sistemi ayağa kaldırıp API testlerini ve kısa bir k6 testini koşar (Actions → CI/CD).

## Kubernetes (kind) ile çalıştırma

Aynı sistem yerel bir Kubernetes kümesinde de çalışır (ücretsiz: Docker + kind + kubectl).

```bash
brew install kind kubectl
make down          # compose ile aynı portları kullanır, önce durdur
make k8s-up        # imajları derler, kümeyi kurar, manifestleri uygular (ilk sefer 10-15 dk)
make k8s-status    # pod / service / HPA durumu
make k8s-down      # kümeyi siler
```

Adresler aynı kalır (gateway :8080, Keycloak :8180, MinIO :9000), bu yüzden `make app` ve `make admin` değişmeden çalışır.
Manifestler `k8s/` klasöründedir: StatefulSet + PVC (veri katmanı), Deployment + probe'lar + kaynak limitleri (servisler),
init container'lar (bağımlılık bekleme), Job (veritabanı ve Kafka topic kurulumu), HPA ve PodDisruptionBudget. Ayrıntı: `k8s/README.md`.

## Adresler

| Ne | Adres |
| --- | --- |
| API Gateway + Swagger UI (tüm servisler) | http://localhost:8080/swagger-ui.html |
| Keycloak yönetim (admin / .env'deki KEYCLOAK_ADMIN_PASSWORD) | http://localhost:8180 |
| RabbitMQ (quizverse / RABBIT_PASSWORD) | http://localhost:15672 |
| Mailpit (gönderilen e-postalar) | http://localhost:8025 |
| Jaeger (dağıtık izleme) | http://localhost:16686 |
| MinIO konsol (minio / MINIO_PASSWORD) | http://localhost:9001 |
| Kibana · Grafana (admin / GRAFANA_PASSWORD) · Prometheus · Kafka UI | :5601 · :3001 · :9090 · :8090 (`make up-all`) |

## Mimari özet

| Servis | Sorumluluk | Veri |
| --- | --- | --- |
| api-gateway | Tek giriş noktası; JWT doğrulama, rate limit (Redis), circuit breaker, CORS | Redis |
| user-service | Profil, ilgi alanları, ilk girişte profil oluşturma (JIT), kullanıcı yasaklama | PostgreSQL |
| quiz-catalog-service | Kategori ağacı, 13 soru tipinde quiz CRUD, medya, yayınlama | MongoDB, MinIO, Redis |
| discovery-service | Arama, filtre, "Senin için" önerileri (CQRS okuma modeli) | Elasticsearch |
| attempt-service | Süreli deneme, otomatik kayıt, puanlama, StartAttempt saga orkestratörü | PostgreSQL, RabbitMQ |
| wallet-service | Kredi defteri (append-only ledger) ve bakiye | PostgreSQL |
| payment-service | Kredi paketleri, idempotent ödeme, webhook (HMAC) | PostgreSQL |
| leaderboard-service | Quiz bazlı sıralama, haftalık sezon, ilk 3'e 3/2/1 kredi | Redis, PostgreSQL |
| engagement-service | Günlük seri (streak), 12 rozet, quiz puanlama (1-5 yıldız + yorum), "soruyu bildir" kuyruğu | PostgreSQL |
| notification-service (NestJS) | WebSocket bildirimleri, anlık aktif kullanıcı, e-posta kuyruğu | MongoDB, Redis, RabbitMQ |
| audit-service | Her olayın denetim kaydı, admin olay ve hata ekranları | Elasticsearch |

Ayrıntılar `docs/` klasöründe (mimari rapor ve diyagramlar).

## Sık karşılaşılan sorunlar

- **"port is already allocated / address already in use":** Bilgisayarında aynı portu kullanan başka bir program var (ör. yerel PostgreSQL). `docker-compose.yml` dosyasında ilgili `ports:` satırının sol tarafındaki sayıyı değiştir (ör. `127.0.0.1:5433:5432`). Servisler birbirine Docker ağı üzerinden bağlandığı için başka bir şeyi değiştirmen gerekmez.
- **Servis "unhealthy" kalıyor:** Bağımlılıkları açılmadan başlamış olabilir. `docker compose logs <servis>` ile logu kontrol et, sonra `docker compose restart <servis>` ile yeniden başlat.
- **Giriş sayfası açılmıyor / "Kimlik sunucusuna ulaşılamıyor":** Keycloak açılışı 1-2 dakika sürer. Telefonda deniyorsan `PUBLIC_HOST` ve `.env` adreslerini kontrol et.
- **401 hatası alıyorum:** `PUBLIC_HOST` değeri değiştiyse token'daki adres (issuer) artık uyuşmuyordur. Çıkış yap ve tekrar giriş yap.
- **Bellek yetmiyor:** Önce `make up` ile sadece çekirdek sistemi aç. Docker Desktop'ta ayrılan RAM'i artır.
- **Her şeyi sıfırla:** `make clean && make up` (bütün veriler silinir, seed verisi yeniden yüklenir).
