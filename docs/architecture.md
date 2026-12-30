# Architecture

## Order states

```mermaid
%%{init: {"state": {"nodeSpacing": 30, "rankSpacing": 22}}}%%
stateDiagram-v2
    [*] --> PENDING_PAYMENT
    PENDING_PAYMENT --> CONFIRMED: paid, or pay on pickup
    PENDING_PAYMENT --> EXPIRED: not paid in 15 min
    PENDING_PAYMENT --> CANCELLED: cancelled
    EXPIRED --> CONFIRMED: paid late, pieces free
    EXPIRED --> CANCELLED: paid late, pieces taken
    CONFIRMED --> PICKED_UP: handed over
    CONFIRMED --> CANCELLED: cancelled or no-show
    PICKED_UP --> RETURNED
    RETURNED --> COMPLETED
```

## No double booking

An active row in `rental_order_items` books one physical piece for its dates.

1. `AvailabilityService` picks pieces that are free for all chosen dates.
2. If two customers pick the same piece at once, this constraint stops the second (409):
   ```sql
   EXCLUDE USING gist (product_item_id WITH =, daterange(start_date, end_date, '[]') WITH &&) WHERE (active)
   ```
3. Actions that change an order lock its row first (`SELECT ... FOR UPDATE`).

## Payment

```mermaid
%%{init: {"sequence": {"mirrorActors": false, "messageMargin": 22, "height": 40, "diagramMarginY": 5}}}%%
sequenceDiagram
    participant W as Web app
    participant A as API
    participant V as VNPay sandbox
    W->>A: POST /api/me/orders/{id}/payment
    A-->>W: Signed VNPay link
    W->>V: Customer pays on the VNPay page
    par IPN, server to server
        V->>A: GET /api/payments/vnpay/ipn
        Note over A: Check signature and amount, lock order,<br/>save payment, confirm order
    and Return, through the browser
        V->>A: GET /api/payments/vnpay/return
        A-->>W: Same processing, then redirect to the result page
    end
```

IPN and return both call `PaymentService.handleVnPay`. Either can arrive first.

- **Same result twice:** nothing changes the second time.
- **Late payment on an expired order:** confirmed if the pieces are free, else cancelled and refunded.
- **Order already paid or cancelled:** the order stays the same, the money is refunded.

Refunds are paid by hand; the app only records them. It does not ask VNPay for a payment status (`querydr`).
