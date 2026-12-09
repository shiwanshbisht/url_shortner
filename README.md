# 🚀 Scalable URL Shortener Backend (Java Spring Boot)

A scalable URL shortener backend service built with **Java 17, Spring Boot 3.2, MongoDB, Redis, and Apache ZooKeeper**.

## 📌 Tech Stack

- **Java 17 + Spring Boot 3.2.5 (Spring Web)** – REST API server & embedded Tomcat
- **Spring Data MongoDB** – Persistent URL storage (`urls` collection) with a unique index on `shortCode`
- **Spring Data Redis (`StringRedisTemplate`)** – Cache-aside URL lookup (`3600s` TTL) and Token Bucket rate limiting (supports both local `redis://` and TLS `rediss://` such as Upstash)
- **Apache ZooKeeper (`3.9.2`)** – Distributed sequential ID generation across counter znodes
- **Base62 Encoding** – Converts numeric IDs into fixed 7-character short codes

## 🔧 Features

- ✨ Unique 7-character Base62 short codes (`Base62Encoder.java`)
- ⚡ Fast redirection using Redis cache with MongoDB fallback
- 🔐 IP-based Token Bucket rate limiting via Redis (`10` max tokens, refills `1` token every `10` minutes)
- 🧠 ZooKeeper-based sequential counter nodes (`/counter/node1`, `/counter/node2`, `/counter/node3`) with optimistic versioned writes and failover across connected clients
- 🗃 Indexed `shortCode` lookup in MongoDB (`Url.java`)
- 🌐 Dynamic `shortUrl` generation from `BASE_URL` or the incoming request context

## ⚙️ Architecture Overview

```text
Client ↔ Spring Boot REST API (UrlController)
           ├── Redis (TokenBucketRateLimiter & RedisCacheService)
           ├── ZooKeeper (ZookeeperIdService)
           └── MongoDB (UrlRepository)
```

## 📂 Project Structure

```text
url-shortener-backend-master/
├── src/
│   ├── main/
│   │   ├── java/com/shiwansh/urlshortener/
│   │   │   ├── config/
│   │   │   │   ├── WebConfig.java                  # Global CORS & rate limiter interceptor registration
│   │   │   │   └── ZookeeperConfig.java            # ZooKeeper multi-node connection & znode bootstrap
│   │   │   ├── controller/
│   │   │   │   └── UrlController.java              # /, /api/create, and /api/{shortCode} endpoints
│   │   │   ├── dto/
│   │   │   │   ├── ShortenRequest.java
│   │   │   │   └── ShortenResponse.java
│   │   │   ├── middleware/
│   │   │   │   └── TokenBucketRateLimiter.java     # Redis-backed HandlerInterceptor rate limiter
│   │   │   ├── model/
│   │   │   │   └── Url.java                        # MongoDB document (shortCode, longUrl, createdAt, clicks)
│   │   │   ├── repository/
│   │   │   │   └── UrlRepository.java              # Spring Data MongoRepository
│   │   │   ├── service/
│   │   │   │   ├── RedisCacheService.java          # Cache get/set/delete helpers (1-hour TTL)
│   │   │   │   └── ZookeeperIdService.java         # Optimistic sequence ID generator
│   │   │   ├── util/
│   │   │   │   └── Base62Encoder.java              # 7-char Base62 encoder
│   │   │   └── UrlShortenerApplication.java        # Spring Boot entrypoint
│   │   └── resources/
│   │       └── application.properties              # Spring Boot config (reads .env)
│   └── test/java/com/shiwansh/urlshortener/        # Unit & MockMvc tests
├── .env                                            # Environment configuration
├── docker-compose.yml                              # Backend + 3-node ZooKeeper ensemble
├── Dockerfile                                      # Multi-stage Maven + Java 17 build
└── pom.xml                                         # Maven dependencies & build config
```

## 📜 API Endpoints

### `GET /`
Health check endpoint.
- **Response:** `heellp`

### `POST /api/create`
Creates a shortened URL (protected by `TokenBucketRateLimiter`).
- **Request Body:**
  ```json
  {
    "longUrl": "https://example.com"
  }
  ```
- **Response (`201 Created`):**
  ```json
  {
    "shortCode": "0004c93",
    "shortUrl": "http://localhost:5000/api/0004c93",
    "longUrl": "https://example.com"
  }
  ```

### `GET /api/{shortCode}`
Looks up `shortCode` in Redis first, falls back to MongoDB (and caches it in Redis for 1 hour), and responds with HTTP `302` redirecting to `longUrl`.

## ⚙️ Environment Variables (`.env`)

`application.properties` automatically loads `.env` via `spring.config.import=optional:file:.env[.properties]`:

```env
PORT=5000
REDIS_HOST=127.0.0.1
REDIS_PORT=6379
REDIS_URL=redis://127.0.0.1:6379
ZOOKEEPER_HOST=localhost
ZOOKEEPER_URLS=localhost:2181
MONGODB_URI=your_mongodb_connection_string
# Optional: override the base URL used in shortUrl responses
# BASE_URL=http://localhost:5000
```

## 🐳 Running with Docker Compose

`docker-compose.yml` builds the Spring Boot app, starts a 3-node ZooKeeper ensemble (`zookeeper1`, `zookeeper2`, `zookeeper3`), and exposes the API on port `8080`:

```bash
docker compose up -d --build
```

## 🏁 Running Locally (Without Docker)

### Prerequisites
- **Java 17** (or higher)
- **Maven 3.8+**
- **Apache ZooKeeper** running locally on `localhost:2181` (if port `8080` is busy, add `admin.enableServer=false` to ZooKeeper's `conf/zoo.cfg`)
- **Redis** running locally on `127.0.0.1:6379` (or an Upstash `rediss://` URL in `REDIS_URL`)
- **MongoDB** (local `mongod` or MongoDB Atlas in `MONGODB_URI`)

### Run Tests
```bash
mvn test
```

### Start the Server
```bash
mvn spring-boot:run
```

Or build and run the executable JAR:
```bash
mvn clean package
java -jar target/url-shortener-backend-1.0.0.jar
```

## 🧠 How Unique ID Generation Works

- Up to three ZooKeeper counter nodes are initialized under `/counter`:
  - `/counter/node1`: offset `1,000,000` (`1000000` – `1999999`)
  - `/counter/node2`: offset `2,000,000` (`2000000` – `2999999`)
  - `/counter/node3`: offset `3,000,000` (`3000000` – `3999999`)
- On each request, a connected ZooKeeper client is selected at random with optimistic versioned writes (`setData` with `stat.getVersion()`) and automatic fallback to remaining clients on failure.
- The generated integer ID is Base62-encoded and zero-padded to 7 characters.

## 🛡 Rate Limiting

- Implemented in `TokenBucketRateLimiter.java` using Redis keys `bucket:tokens:<ip>` and `bucket:lastRefill:<ip>`.
- **Bucket capacity:** `10` tokens
- **Refill rate:** `1` token every `10` minutes (`600` seconds)

## 👨‍💻 Author

**Shiwansh Singh Bisht**
"# url_shortner" 
