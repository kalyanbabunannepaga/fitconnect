# FitConnect

A gym class booking app: Java 21, Spring Boot, PostgreSQL, Kafka and Angular.
Payments are simulated, or Razorpay **test mode** if you add test keys. No real money moves.

## Features

- A week of class slots with live seat counts
- Book, pay, reschedule and cancel; unpaid seats are freed after 10 minutes
- Monthly membership (₹999) with a one-time 7-day free trial; booking, rescheduling and the
  assistant are member features, and each class costs ₹299
- Member and admin logins (BCrypt passwords, signed JWT tokens)
- Member-to-admin chat, and an admin screen to reply and add slots
- With a language model set up, the admin can manage classes and members by chat; each change needs a tap
- With a language model set up, every message to the front desk gets an AI reply, labelled as such. It can look
  things up for that member but cannot change anything, and it does not see earlier messages
- Assistant: keyword commands by default, a language model with tool calling if configured
- Booking messages delivered to an in-app inbox through Kafka, and shown without reloading the page
- A live demo: 200 people compete for 20 seats

## Run it

    bash run.sh        # needs only Docker: runs the tests, then starts the app

Open http://localhost:8080. API docs are off by default; put `API_DOCS=true` in `.env` to serve
`/swagger-ui.html`. The Render setup turns them on.
The first run creates `.env` with your admin email and a random password.

Optional settings in `.env`: `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET` (test keys only),
`LLM_API_KEY`, `LLM_MODEL` (any OpenAI-compatible service; `LLM_BASE_URL` defaults to Groq).
To use these optional values, run `run.sh` again.

## Put it on a server

On a Linux server with Docker, 4 GB of memory and ports 80 and 443 open:

    bash deploy.sh 203.0.113.7        # its public address, or a domain that points to it

This builds and starts everything with HTTPS. Without a domain the site gets a free name from sslip.io, such as
`https://203-0-113-7.sslip.io`. The admin login is in `.env` on the server. Run it again to update.

### Or on Render, free and without a card

`render.yaml` describes all three services and Redis. In Render choose New > Blueprint and this repository, then
fill in the database address from [Neon](https://neon.com) and an admin login. Differences from the full setup:
it sleeps after 15 idle minutes and wakes slowly, there is no Kafka, and email codes are off because Render's free
plan blocks mail.

## How it works

```mermaid
flowchart LR
  UI[Angular] --> G[Gateway]
  G --> API[Classes and bookings]
  G --> P[Accounts and logins]
  P --> DB
  API -->|one transaction| DB[(PostgreSQL)]
  Relay[Outbox relay] --> DB
  Relay --> K[Kafka booking-events]
  K --> C[Consumer] --> Inbox[(Member inbox)]
  C -.failures.-> DLT[Dead-letter topic]
  C -.changed.-> API
  API -.live updates.-> UI
```

### Live updates

A page keeps one connection open to `GET /api/updates` (Server-Sent Events). When a notification is stored or
a member writes to the front desk, the server sends the single word "changed", and the page reads its usual
addresses again. The stream carries no data, so it cannot show one member's messages to another.

- It opens only while the tab is visible, and ends when the login token does.
- One person can have 5 at a time. A heartbeat every 20 seconds removes connections that are gone.
- After a lost connection the page waits longer before each new try. A slow poll every 60 seconds covers the rest.

### Idempotency (repeating a request is safe)

| Where | How |
|---|---|
| Booking | `Idempotency-Key` header; a repeat returns the first booking, a changed request is rejected |
| Payment confirmation | A booking that is already confirmed is returned unchanged |
| Message delivery | Unique event id, so a message delivered twice is stored once |

### ACID (all or nothing)

- **Atomicity:** seat count, booking, payment record and event are saved in one transaction.
- **Consistency:** database constraints block overselling and duplicate bookings.
- **Isolation:** a conditional `UPDATE` takes a seat; row locks guard changes to a booking;
  slot rows are locked in id order to avoid deadlocks.
- **Durability:** provided by PostgreSQL commits.

No transaction stays open while calling the payment provider (`CheckoutService`).

### SOLID

- **Single responsibility:** controllers only translate HTTP, one for each part of the app. Booking rules,
  checkout, the timetable, notifications and support are separate services.
- **Open/closed and substitution:** `PaymentGateway`, `EventPublisher`, `AssistantEngine`, `ClassPlanner`
  and `MealPlanner` each have two implementations. A new way to plan a week is one new class; `PlanService` does
  not change.
- **Interface segregation:** those interfaces are small.
- **Dependency inversion:** callers receive interfaces through their constructors.

## Tests

`run.sh` runs them against PostgreSQL, with Kafka inside the test. They cover overselling,
repeated requests, forged payment signatures, hold expiry, rescheduling, refunds, retries,
access rules and Kafka delivery. They also check that another member's booking cannot be read, paid, moved
or cancelled, and that live updates reach only their owner and the admin.

The code standards are in `checkstyle.xml`. One warning fails the build.

## Email login codes

Besides a password, a member can log in with a 6-digit code sent by email. Double-click
`setup-email.command` to switch it on with a Gmail app password. Without it the option stays hidden.

- The code is stored only as a hash, lasts 5 minutes, works once and allows 5 tries.
- A new code can be sent once a minute; the gateway also limits requests per address.
- The reply is the same whether or not the account exists.
- When email is set up, sign-up also needs a code sent to the new address.
- Accounts made before that confirm their address once, at their next login, with the password and a code.
- On a server, `bash setup-live.command user@server your.domain` sets the Gmail sender and the admin login.

## Front end

Angular 22 with standalone components, signals, typed reactive forms and Bootstrap 5.
The glass theme changes Bootstrap through its CSS variables.

- `core/` services, the HTTP interceptor and data types
- `features/` one folder for each screen
- `layout/` and `shared/` parts used across screens

## Security

- A login ends 15 minutes after sign-in, for members and the admin.
- A Content Security Policy at the gateway allows scripts only from the app and Razorpay.
- `run.sh` creates private database and Redis passwords in `.env`, which is not committed.
- Only the gateway is reachable from outside the Docker network. Monitoring addresses other than the health
  check are closed in the service too.
- Where services have public addresses (Render), they refuse requests that did not come through the gateway.
- There is no default database password; the app does not start its database without one.
- The address that approves a simulated payment does not exist when Razorpay keys are set.
- Messages to the front desk, chats, bookings, plans and demo runs are limited per person, and chat history is
  limited in length, because a language model is paid by length.
- An access token already issued keeps working after logout or blocking until it ends, at most 15 minutes.

## Limits

- Messages go to the in-app inbox, not email or SMS.
- Chat between a member and the front desk is not stored on the server. Each device keeps its own history, and
  a message not yet received is held in memory, so a restart loses it. "Active now" is kept in memory too.
- Delivery is at-least-once; the consumer ignores duplicates.
- A failed refund is left as `REFUND_PENDING` and tried again every five minutes; there is no admin screen for them.
- The gateway counts its rate limits in Redis. The limits inside the service are counted in memory, per copy.
- Live updates are kept in memory too. With several copies of the service, a page may learn of a change only
  from its 60-second poll.
- Hosting without Kafka delivers messages directly.

## MCP server (use the gym from an AI app)

`POST /mcp` speaks the Model Context Protocol (stateless Streamable HTTP), built with Spring AI.

| Tool | What it does |
|---|---|
| `list_classes` | Upcoming classes and free seats |
| `my_bookings` | Your active bookings |
| `book_class` | Hold a seat (payment is finished on the website) |
| `reschedule_booking` | Move to another slot of the same class |
| `cancel_booking` | Cancel |

Safety: a login token is required; the member is taken from the token, never from
what the model says; the same membership and seat rules as the website apply;
calls are rate limited. The `confirmed` flag asks the AI app to check with the
member first. It is a prompt to the model, not a security control.

The token is the access token from `/api/auth/login` and lasts 15 minutes.

## Assistant safety

The language model can read classes and bookings but cannot change them. When it
wants to book, move, cancel or write to the admin, the member gets a **Confirm** button, and that tap
runs exactly what was shown, without the model. `AssistantConfirmTest` checks this.
