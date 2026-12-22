# Pagefold: online bookstore

![CI](https://github.com/<your-username>/pagefold/actions/workflows/ci.yml/badge.svg)

A full stack online bookstore. Customers browse a catalogue, sign in, fill a cart and place orders. Admins manage books, move orders through a workflow and read a sales dashboard. The backend is Spring Boot with Spring Security and JWT authentication, JPA on MySQL (or in-memory H2), and the frontend is a single-page app in plain JavaScript.

<!-- Add screenshots after you run the app: ![Shop](docs/shop.png) ![Admin](docs/admin.png) -->

## Demo accounts

Created automatically on first start (demo data only):

| Role     | Email                 | Password   |
|----------|-----------------------|------------|
| Customer | reader@pagefold.com   | Reader@123 |
| Admin    | admin@pagefold.com    | Admin@123  |

The sign-in dialog has one-click buttons that fill these in. Change the admin password with the `ADMIN_PASSWORD` environment variable.

## Features

**Customers**
- Browse and search the catalogue, filter by category using the "shelf" of spines, sort and page
- Create an account, sign in, stay signed in with a JWT
- Cart with quantity limits that follow real stock; checkout with a shipping address
- Order history, and cancel an order until it ships

**Admins**
- Dashboard: revenue, orders by status, top sellers, low-stock list
- Add, edit and delete books
- Move orders through `PLACED -> SHIPPED -> DELIVERED`, or cancel

**Backend and engineering**
- Stateless authentication: BCrypt password hashes, signed JWTs, role-based access (`USER`, `ADMIN`)
- Transactional checkout with row locking, so stock can never go negative or be oversold
- Server-side price calculation (the client never sends prices)
- Bean Validation, one global exception handler, consistent JSON errors
- OpenAPI docs with a JWT "Authorize" button in Swagger UI
- Integration tests with the real security filter chain, plus unit tests
- Docker, Docker Compose with MySQL, GitHub Actions CI

## Tech stack

| Layer          | Technology                                            |
|----------------|-------------------------------------------------------|
| Frontend       | HTML, CSS, vanilla JavaScript (no build step)         |
| Backend        | Java 17, Spring Boot 3.3, Spring MVC                  |
| Security       | Spring Security 6, JWT (jjwt), BCrypt                 |
| Persistence    | Spring Data JPA (Hibernate), MySQL 8 or H2            |
| API docs       | springdoc-openapi (Swagger UI)                        |
| Testing        | JUnit 5, MockMvc, Spring Security Test                |
| Build / deploy | Maven, Docker, Docker Compose, GitHub Actions         |

## Architecture

```
Browser (SPA)  --HTTP + JSON + Bearer token-->  JwtAuthFilter  -->  Controller
                                                                       |
                                          Repository  <--  Service  <--+
                                              |
                                        MySQL / H2
```

```
src/main/java/com/example/pagefold
├── PagefoldApplication.java
├── security/      JwtService, JwtAuthFilter, SecurityConfig, CustomUserDetailsService
├── controller/    Auth, Book, Order and Admin REST endpoints
├── service/       AuthService, BookService, OrderService (checkout), StatsService
├── repository/    Spring Data repositories (JPQL, row locking, aggregates)
├── model/         User, Book, CustomerOrder, OrderItem, Role, OrderStatus
├── dto/           Request and response records, validation rules
├── exception/     Custom exceptions and the global handler
└── config/        Seed data and OpenAPI setup
src/main/resources/static   Single-page frontend (index.html, style.css, app.js)
src/test/java               Integration and unit tests
```

### How a request is authenticated

1. `POST /api/auth/login` checks the email and password through Spring's `AuthenticationManager` (BCrypt comparison) and returns a signed JWT.
2. The browser sends `Authorization: Bearer <token>` on every later request.
3. `JwtAuthFilter` verifies the signature and expiry, loads the user and marks the request authenticated.
4. `SecurityConfig` decides access by URL: public catalogue reads, `ADMIN` for `/api/admin/**` and book changes, signed-in users for everything else under `/api`.
5. Missing or invalid token gives `401`. A valid token without the right role gives `403`.

## Getting started

**Prerequisites:** JDK 17+ and Maven 3.8+. No database needed: it starts with in-memory H2.

```bash
git clone https://github.com/<your-username>/pagefold.git
cd pagefold
mvn spring-boot:run
```

Open:

- App: http://localhost:8082
- Swagger UI: http://localhost:8082/swagger-ui.html

Run the tests:

```bash
mvn test
```

### Run with MySQL using Docker Compose

```bash
docker compose up --build
```

Then open http://localhost:8080. Data survives restarts in a Docker volume. To set your own passwords and JWT secret, copy `.env.example` to `.env` and edit it first.

### Configuration

| Variable                 | Default                     | Purpose                                      |
|--------------------------|-----------------------------|----------------------------------------------|
| `PORT`                   | `8082`                      | HTTP port                                    |
| `DB_URL`                 | in-memory H2                | JDBC URL (use MySQL for real deployments)    |
| `DB_USERNAME`/`DB_PASSWORD` | `sa` / empty             | Database credentials                         |
| `JWT_SECRET`             | development value           | Signing key, at least 32 characters          |
| `JWT_EXPIRATION_MINUTES` | `60`                        | Token lifetime                               |
| `ADMIN_PASSWORD`         | `Admin@123`                 | Password of the seeded admin                 |

## REST API

| Method | Endpoint                          | Access   | Description                                  |
|--------|-----------------------------------|----------|----------------------------------------------|
| POST   | `/api/auth/register`              | Public   | Create an account, returns a JWT             |
| POST   | `/api/auth/login`                 | Public   | Sign in, returns a JWT                       |
| GET    | `/api/auth/me`                    | Signed in| Current account                              |
| GET    | `/api/books`                      | Public   | Search, filter, sort and page                |
| GET    | `/api/books/categories`           | Public   | Categories with book counts                  |
| GET    | `/api/books/{id}`                 | Public   | One book                                     |
| POST   | `/api/books`                      | Admin    | Add a book                                   |
| PUT    | `/api/books/{id}`                 | Admin    | Update a book                                |
| DELETE | `/api/books/{id}`                 | Admin    | Delete a book                                |
| POST   | `/api/orders`                     | Signed in| Check out the cart                           |
| GET    | `/api/orders/mine`                | Signed in| My orders                                    |
| POST   | `/api/orders/{id}/cancel`         | Signed in| Cancel my order (only while `PLACED`)        |
| GET    | `/api/admin/stats`                | Admin    | Revenue, status counts, top sellers, low stock |
| GET    | `/api/admin/orders`               | Admin    | All orders, paged                            |
| PUT    | `/api/admin/orders/{id}/status`   | Admin    | Move an order to its next status             |

Try it with curl:

```bash
TOKEN=$(curl -s -X POST localhost:8082/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"reader@pagefold.com","password":"Reader@123"}' | jq -r .token)

curl -X POST localhost:8082/api/orders \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"items":[{"bookId":1,"quantity":1}],"shippingAddress":"12 MG Road, Bengaluru 560038"}'
```

## Design decisions (interview talking points)

**Security**
- **Stateless JWT instead of server sessions.** Any server instance can verify a token with the shared secret, so the app scales horizontally. The trade-off is that a token cannot be revoked before it expires; short lifetimes and refresh tokens address that.
- **BCrypt for passwords.** It is deliberately slow and adds a random salt, so stolen hashes are expensive to crack. Plain passwords are never stored or logged.
- **Roles are assigned on the server.** Registration always creates a `USER`; an extra `role` field in the request is ignored (this is covered by a test).
- **Same error for unknown email and wrong password**, so attackers cannot discover which emails have accounts.
- **CSRF protection is disabled on purpose.** CSRF attacks rely on the browser attaching credentials automatically (cookies). This API uses a header token and no session, so that attack does not apply.
- **`JwtAuthFilter` is created inside `SecurityConfig`, not as a `@Component`.** A filter bean would also be registered as a plain servlet filter and run outside the security chain.

**Data and transactions**
- **Checkout is one transaction.** If any book is short, the exception rolls back everything, so stock is never reduced for a failed order (covered by a test).
- **Pessimistic row locks (`SELECT ... FOR UPDATE`)** stop two customers buying the last copy at once. Rows are locked in id order to avoid deadlocks.
- **Prices come from the database**, never from the request, so a customer cannot change what they pay.
- **Order lines store a snapshot** of title and price, so changing or deleting a book never rewrites history.
- **`BigDecimal` for money**, never `double`.
- **`default_batch_fetch_size` and an entity graph** remove the N+1 query problem on order lists.
- **An order status state machine** (`PLACED -> SHIPPED -> DELIVERED`, cancel only before shipping) keeps data consistent.

**API design**
- Request and response DTOs (Java records) are separate from entities, so the password hash can never leak into a response.
- Sort fields are whitelisted and page sizes capped.
- One `@RestControllerAdvice` produces consistent errors: 400, 401, 403, 404, 409.

## Known limitations and next steps

These are honest answers to "what would you improve?":

- The cart lives in the browser's `localStorage`. A server-side cart would sync across devices.
- The JWT is kept in `localStorage`, which an XSS bug could read. An `HttpOnly` cookie with CSRF protection is the more hardened choice. (The frontend builds all DOM with `textContent` to prevent XSS.)
- No refresh tokens, login rate limiting or email verification.
- Payments are not implemented: checkout creates the order only. Integrating Razorpay or Stripe would be the next feature.
- Add Flyway migrations instead of `ddl-auto=update`, and Testcontainers to run the tests against real MySQL.
- Deploy it (Render, Railway, AWS) and add the live link here.

## License

MIT. See [LICENSE](LICENSE).
