# mytaxi

A working taxi app for the main road: drivers go online and pick up waiting passengers,
passengers pin a pickup and pay from a wallet or in cash, and the taxi owner sees the
day's money, who is riding in which taxi, and each driver's daily check-in.

- **Backend:** Java 21, Spring Boot 3.3, Spring Security + JWT, Spring Data JPA, Flyway,
  Bean Validation, WebSocket/STOMP (SockJS)
- **Database:** H2 (local dev, file-backed, PostgreSQL compatibility mode) or PostgreSQL
- **Frontend:** a single-page app served by the backend from `src/main/resources/static`
  (plain HTML/CSS/JS, no build step), talking to the REST API and listening on STOMP `/topic/map`
- **Build:** Maven

---

## Run it

Requirements: JDK 21 and Maven 3.9+ (the demo was built and tested with Temurin 21).

```bash
cd mytaxi
mvn spring-boot:run
```

Open <http://localhost:8080>. The database is created by Flyway on first start at
`./data/mytaxi.mv.db` and seeded with sample data. To start from a clean slate, stop the app
and delete the `data/` folder.

Run the tests:

```bash
mvn test
```

Package and run the jar:

```bash
mvn -DskipTests package
java -jar target/mytaxi-1.0.0.jar
```

### Demo logins

Password for every demo account: **`mytaxi123`**

| Role      | Username     | What you see                                                        |
|-----------|--------------|---------------------------------------------------------------------|
| Passenger | `passenger1` | Lerato Nkosi – R120 wallet, 2 discounts (10% and 20% active)        |
| Passenger | `passenger2` | Ayesha Patel – R18.50 wallet, 15% weekend discount                  |
| Driver    | `driver1`    | Sipho Dlamini – taxi MT 001 GP, owner Thabo Mokoena                 |
| Driver    | `driver2`    | Naledi Khumalo – taxi MT 002 GP                                     |
| Driver    | `driver3`    | Johan van Wyk – taxi MT 003 GP                                      |
| Owner     | `owner1`     | Thabo Mokoena – 3 taxis, 3 drivers, earnings dashboard, check-ins   |

### Click-through demo (5 minutes)

1. Sign in as **passenger1**, pick a pickup stop (click the map or the dropdown), pick a
   destination and *Pay with wallet*, press **Request pickup**. A blue waiting pin appears.
2. In a second browser window (or private window) sign in as **driver1**, press **Go online**
   (the taxi shows on the map), then **Accept** the waiting rider in the waiting list.
3. Back as the passenger: the trip shows *Taxi on the way*. As the driver: **Start trip**,
   then choose the end stop and **End trip** — the wallet is charged and the discount applied.
4. As **owner1**: earnings by day (cash vs in-app), per driver, per taxi, who is on each taxi,
   and the check-in list.
5. As **driver1**: fill in the **Daily check-in** (cash taken and amount handed over) and submit;
   it appears under the owner's *Driver check-ins*, where the owner can mark it received.

Live updates arrive over STOMP; two windows side by side show the map change without a refresh.

---

## What each role can do

**Passenger**
- Pin a pickup on the main road (click the map or choose a stop) and request a trip; optional
  destination gives an exact fare, otherwise a 3 km estimate is used
- Pay from the wallet or cash; wallet payment is refused up front when the balance is short
- See wallet balance, trip count, trip history, active trip, applicable discounts
- Plan the next trip between two stops (distance, fare, discount, what the wallet covers)
- Top up the wallet, cancel a trip before it starts

**Driver**
- Go online / offline (offline is refused mid-trip); appears on the map while online
- Sees every waiting passenger with location, payment method and estimated fare
- Accept a waiting passenger (only one open trip at a time, one driver wins), start, end the trip
- Daily check-in to the owner: trips done, cash and in-app money are computed from the day's
  completed trips; the driver confirms cash taken and amount handed over (cannot over-claim)

**Owner**
- Earnings by day (cash vs in-app), per driver, per taxi, over a 14-day window
- Live view of who is riding in each taxi
- Every driver's daily check-in, and mark a check-in as received

---

## Architecture

```
src/main/java/com/mytaxi
├── MytaxiApplication.java
├── config/       Pricing (fare rules, bound from mytaxi.pricing.*)
├── domain/       JPA entities: AppUser, Driver, Passenger, Owner, Taxi, Trip, Payment,
│                 WalletTransaction, Discount, DailyCheckIn, Location (+ enums)
├── repo/         Spring Data repositories
├── dto/          API request/response records (Java records + validation annotations)
├── security/     JWT issue/parse, JWT filter, Spring Security config
├── service/      AuthService, TripService, DriverService, WalletService, OwnerService,
│                 FareService, TripMapper, CurrentUser, BusinessException/NotFoundException
├── web/          REST controllers (auth, passenger, driver, owner, map) + error handler
└── ws/           STOMP broker config and MapEventPublisher
src/main/resources
├── db/migration/ V1__init.sql (schema), V2__seed.sql (demo data)
└── static/       index.html, css/app.css, js/app.js, img/mytaxi-logo.png
```

### Entities and key rules

- `AppUser` holds login (username, bcrypt hash), role and status; `Driver`, `Passenger`,
  `Owner` are 1:1 profiles pointing at it.
- `Taxi` belongs to an `Owner`; a `Driver` is assigned one taxi and one owner.
- `Trip` records pickup/drop-off stops with coordinates, distance on the main road, fare,
  discount amount, amount due, payment method and status
  (`REQUESTED → ACCEPTED → IN_PROGRESS → COMPLETED`, or `CANCELLED`).
- `Payment` is 1:1 with a trip (`PENDING` → `PAID`, or `FAILED` when cancelled).
- `WalletTransaction` is a signed ledger (`TOP_UP`, `TRIP_PAYMENT`) with balance after.
- `Discount` is a percentage per passenger with a validity window; the best *active* discount
  is applied when a trip is priced.
- `DailyCheckIn` is unique per driver per day.
- `Location` is a stop on the main road (name, lat/lng, `roadKm` position used for distance).
- **Pricing:** `baseFare + perKm × km`, never below `minimumFare`, then the discount.
  Defaults: R10 base, R12.50/km, R15 minimum (override in `application.yml` or env).
- Money is `BigDecimal` rounded to cents; day boundaries use Africa/Johannesburg.

### REST API (JWT in `Authorization: Bearer …`)

| Method | Path | Role | Purpose |
|---|---|---|---|
| POST | `/api/auth/login` | – | `{username,password}` → token |
| POST | `/api/auth/register` | – | create a DRIVER / PASSENGER / OWNER account |
| GET | `/api/passenger/me` | PASSENGER | profile, balance, trip count, active trip, discounts |
| GET | `/api/passenger/wallet` | PASSENGER | balance + transactions |
| POST | `/api/passenger/wallet/top-up` | PASSENGER | `{amount}` |
| GET | `/api/passenger/discounts` | PASSENGER | discounts with `active` flag |
| GET | `/api/passenger/locations` | PASSENGER | stops on the main road |
| GET | `/api/passenger/plan?from=&to=` | PASSENGER | fare estimate for the next trip |
| GET | `/api/passenger/trips` | PASSENGER | trip history |
| POST | `/api/passenger/trips` | PASSENGER | `{lat,lng,pickupName,paymentMethod,dropoffName?}` |
| POST | `/api/passenger/trips/{id}/cancel` | PASSENGER | `{reason}` |
| GET | `/api/driver/me` | DRIVER | state: online, taxi, active trip, checked in |
| POST | `/api/driver/online?lat=&lng=` | DRIVER | go online |
| POST | `/api/driver/offline` | DRIVER | go offline |
| POST | `/api/driver/move?lat=&lng=` | DRIVER | update position (pushes to the map) |
| GET | `/api/driver/waiting` | DRIVER | waiting passengers |
| POST | `/api/driver/trips/{id}/accept` | DRIVER | accept a waiting passenger |
| POST | `/api/driver/trips/{id}/start` | DRIVER | start the trip |
| POST | `/api/driver/trips/{id}/complete` | DRIVER | `{dropoffName?}` → final fare, payment |
| GET | `/api/driver/trips` | DRIVER | trip history |
| POST | `/api/driver/check-in` | DRIVER | `{cashTaken,amountHandedOver,notes?}` |
| GET | `/api/driver/check-ins` | DRIVER | own check-ins |
| GET | `/api/owner/dashboard` | OWNER | earnings by day / driver / taxi |
| GET | `/api/owner/taxi-occupancy` | OWNER | passengers on each taxi |
| GET | `/api/owner/check-ins?date=` | OWNER | driver check-ins |
| POST | `/api/owner/check-ins/{id}/received` | OWNER | mark received |
| GET | `/api/map/state` | any signed-in | waiting passengers, online drivers, stops |

Errors come back as `{timestamp, status, message, fields?}` with 400 (validation),
401 (auth), 403 (wrong role), 404, 409 (business rule), 402 (wallet too low).

### WebSocket / STOMP

Connect SockJS to `/ws`, subscribe to:

- `/topic/map/drivers` – `DRIVER_ONLINE`, `DRIVER_OFFLINE`, `DRIVER_MOVED`
- `/topic/map/passengers` – `PASSENGER_WAITING`, `PASSENGER_TAKEN`, `PASSENGER_LEFT`
- `/topic/map/trips` – `TRIP_ACCEPTED`, `TRIP_STARTED`, `TRIP_COMPLETED`, `TRIP_CANCELLED`,
  `CHECK_IN_SUBMITTED`
- `/topic/map` – everything (what the demo UI uses)

Each frame is `{type, payload, at}`.

---

## PostgreSQL

H2 is used by default so the app runs with no setup. For PostgreSQL:

```bash
createdb mytaxi
psql mytaxi -c "CREATE USER mytaxi WITH PASSWORD 'mytaxi'; GRANT ALL ON DATABASE mytaxi TO mytaxi;"
```

```bash
DB_URL=jdbc:postgresql://localhost:5432/mytaxi DB_USERNAME=mytaxi DB_PASSWORD=mytaxi \
  java -jar target/mytaxi-1.0.0.jar --spring.profiles.active=postgres
```

The Flyway migrations are written to run unchanged on both databases. Set
`MYTAXI_JWT_SECRET` (32+ characters) outside local development.

## Tests

`mvn test` runs:

- `FareServiceTest` – distance, base + per-km, minimum fare, best active discount (unit)
- `TripFlowServiceTest` – request → accept → start → complete with wallet payment, wallet
  refusal, cash with empty wallet, off-road tap rejected, one open trip per passenger,
  offline driver refused, only one driver can take a rider, cancel, top-up, discount applied
- `CheckInAndOwnerServiceTest` – check-in totals and single check-in per day, over-claiming
  cash refused, hand-over validation, owner dashboard cash vs in-app per driver and taxi,
  passengers on each taxi, mark received, offline refused mid-trip, only completed trips count

(23 tests, Spring Boot tests run against H2 with the real Flyway schema.)
