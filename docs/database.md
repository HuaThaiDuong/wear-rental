# Database

PostgreSQL 17, 33 tables. Flyway creates the tables from
[db/migration](../backend/src/main/resources/db/migration). The diagrams come from `information_schema` of a database
with all migrations applied.

- The diagrams show keys and main columns only.
- Tables from another group appear with their key only.
- Line labels are foreign key columns.
- Money columns are whole numbers of VND. Times are stored as `timestamptz`.

## Accounts

```mermaid
erDiagram
    users {
        bigint id PK
        varchar email UK
        varchar role
        varchar status
        integer token_version
        boolean must_change_password
    }
    password_reset_tokens {
        bigint id PK
        bigint user_id FK
        varchar token_hash UK
        timestamptz expires_at
        timestamptz used_at
    }
    login_throttles {
        varchar email PK
        integer failures
        timestamptz window_started_at
        timestamptz locked_until
    }
    audit_logs {
        bigint id PK
        bigint actor_id FK
        varchar action
        varchar target_type
        bigint target_id
        timestamptz created_at
    }
    notifications {
        bigint id PK
        bigint user_id FK
        varchar kind
        varchar title
        timestamptz read_at
    }
    users ||--o{ password_reset_tokens : user_id
    users |o--o{ audit_logs : actor_id
    users ||--o{ notifications : user_id
```

`login_throttles` has no foreign key: it also counts emails that have no account.

| Table | Description |
|---|---|
| `users` | Accounts of customers, staff and admins, with profile and body measurements. |
| `password_reset_tokens` | Password reset links. Only the SHA-256 hash of the token is stored. |
| `login_throttles` | Failed sign-in count per email, used for the temporary lock. |
| `audit_logs` | Log of sensitive actions: sign-in, account, catalogue, voucher and review changes. |
| `notifications` | Messages shown under the bell icon. |

## Products

```mermaid
erDiagram
    categories {
        bigint id PK
        varchar name
        varchar slug UK
    }
    size_chart_rows {
        bigint id PK
        bigint category_id FK
        varchar size
        varchar height_cm
        varchar weight_kg
    }
    products {
        bigint id PK
        bigint category_id FK
        varchar name
        varchar slug UK
        bigint price_per_day
        bigint deposit_amount
        varchar status
    }
    product_media {
        bigint id PK
        bigint product_id FK
        varchar type
        varchar url
        boolean is_primary
    }
    product_items {
        bigint id PK
        bigint product_id FK
        varchar code UK
        varchar size
        varchar status
        varchar color
    }
    occasions {
        bigint id PK
        varchar name
        varchar slug UK
    }
    product_occasions {
        bigint product_id PK, FK
        bigint occasion_id PK, FK
    }
    categories ||--o{ size_chart_rows : category_id
    categories ||--o{ products : category_id
    products ||--o{ product_media : product_id
    products ||--o{ product_items : product_id
    occasions ||--o{ product_occasions : occasion_id
    products ||--o{ product_occasions : product_id
```

| Table | Description |
|---|---|
| `categories` | Product categories. |
| `size_chart_rows` | Size chart of a category, one row per size. |
| `products` | Clothing models with rental price and deposit. |
| `product_media` | Photos and videos of a product (links only). |
| `product_items` | Physical pieces. Each piece has its own code, size and status. |
| `occasions` | Occasions used to filter products. |
| `product_occasions` | Links products and occasions (many to many). |

## Orders and payments

```mermaid
erDiagram
    stores {
        bigint id PK
        varchar name
        varchar status
    }
    cart_items {
        bigint id PK
        bigint user_id FK
        bigint product_id FK
        varchar size
        varchar color
        date start_date
        date end_date
        integer quantity
    }
    rental_orders {
        bigint id PK
        bigint user_id FK
        bigint store_id FK
        varchar channel
        varchar status
        date start_date
        date end_date
        bigint total_amount
        timestamptz hold_expires_at
        timestamptz paid_at
        bigint created_by FK
        bigint picked_up_by FK
    }
    rental_order_items {
        bigint id PK
        bigint order_id FK
        bigint product_id FK
        bigint product_item_id FK
        date start_date
        date end_date
        boolean active
        bigint late_fee
        bigint damage_fee
        bigint inspected_by FK
    }
    payments {
        bigint id PK
        bigint order_id FK
        varchar type
        varchar method
        bigint amount
        varchar status
        bigint provider_order_code UK
        bigint created_by FK
        varchar purpose
        bigint processed_by FK
        bigint extension_id FK
    }
    order_extensions {
        bigint id PK
        bigint order_id FK
        date old_end_date
        date new_end_date
        bigint fee
        varchar status
        bigint created_by FK
    }
    order_events {
        bigint id PK
        bigint order_id FK
        varchar type
        varchar message
        bigint actor_id FK
        timestamptz created_at
    }
    vouchers {
        bigint id PK
        varchar code UK
        varchar type
        bigint value
        boolean active
        bigint created_by FK
    }
    voucher_redemptions {
        bigint id PK
        bigint voucher_id FK
        bigint order_id FK, UK
        bigint user_id FK
        bigint discount_amount
        timestamptz released_at
    }
    product_items {
        bigint id PK
    }
    products {
        bigint id PK
    }
    users {
        bigint id PK
    }
    products ||--o{ cart_items : product_id
    users ||--o{ cart_items : user_id
    users |o--o{ rental_orders : created_by
    users |o--o{ rental_orders : picked_up_by
    stores ||--o{ rental_orders : store_id
    users |o--o{ rental_orders : user_id
    users |o--o{ rental_order_items : inspected_by
    rental_orders ||--o{ rental_order_items : order_id
    products ||--o{ rental_order_items : product_id
    product_items ||--o{ rental_order_items : product_item_id
    users |o--o{ payments : created_by
    order_extensions |o--o{ payments : extension_id
    rental_orders ||--o{ payments : order_id
    users |o--o{ payments : processed_by
    users |o--o{ order_extensions : created_by
    rental_orders ||--o{ order_extensions : order_id
    users |o--o{ order_events : actor_id
    rental_orders ||--o{ order_events : order_id
    users |o--o{ vouchers : created_by
    rental_orders ||--o| voucher_redemptions : order_id
    users ||--o{ voucher_redemptions : user_id
    vouchers ||--o{ voucher_redemptions : voucher_id
```

Double booking is stopped by the constraint `ex_rental_item_no_overlap` on `rental_order_items`. See
[architecture.md](architecture.md#no-double-booking).

| Table | Description |
|---|---|
| `stores` | Stores. An order belongs to one store. |
| `cart_items` | Cart lines of a customer. |
| `rental_orders` | Rental orders, online or at the counter, with money totals and dates. |
| `rental_order_items` | One row per rented piece. `active` rows keep the piece booked for the dates. |
| `payments` | Money in (`CHARGE`) and money out (`REFUND`). |
| `order_extensions` | Requests to extend a rental. |
| `order_events` | History of an order. |
| `vouchers` | Discount codes. |
| `voucher_redemptions` | Use of a voucher by an order. `released_at` is set when the use is given back. |

## Operations

```mermaid
erDiagram
    maintenance_tickets {
        bigint id PK
        bigint product_item_id FK
        varchar type
        varchar status
        bigint source_order_item_id FK
        bigint cost
        date due_date
        bigint created_by FK
        bigint completed_by FK
    }
    rental_policies {
        varchar code PK
        bigint value
        varchar unit
        bigint min_value
        bigint max_value
        bigint updated_by FK
    }
    policy_changes {
        bigint id PK
        varchar code FK
        bigint old_value
        bigint new_value
        bigint changed_by FK
        timestamptz changed_at
    }
    job_runs {
        bigint id PK
        varchar job
        varchar trigger
        timestamptz started_at
        integer affected
        varchar status
    }
    email_outbox {
        bigint id PK
        varchar kind
        varchar dedupe_key UK
        varchar status
        integer attempts
        timestamptz next_attempt_at
    }
    flyway_schema_history {
        integer installed_rank PK
        varchar version
        varchar script
        boolean success
    }
    product_items {
        bigint id PK
    }
    rental_order_items {
        bigint id PK
    }
    users {
        bigint id PK
    }
    users |o--o{ maintenance_tickets : completed_by
    users |o--o{ maintenance_tickets : created_by
    product_items ||--o{ maintenance_tickets : product_item_id
    rental_order_items |o--o{ maintenance_tickets : source_order_item_id
    users |o--o{ rental_policies : updated_by
    users |o--o{ policy_changes : changed_by
    rental_policies ||--o{ policy_changes : code
```

`job_runs`, `email_outbox` and `flyway_schema_history` have no foreign keys.

| Table | Description |
|---|---|
| `maintenance_tickets` | Cleaning and repair tickets of physical pieces. |
| `rental_policies` | Rental rules that admins can change, such as fees and limits. |
| `policy_changes` | History of rental rule changes. |
| `job_runs` | Log of background job runs. |
| `email_outbox` | Queue of emails to send, with retry data. |
| `flyway_schema_history` | Applied migrations. Flyway creates and manages this table. |

## Interaction

```mermaid
erDiagram
    wishlist_items {
        bigint id PK
        bigint user_id FK
        bigint product_id FK
    }
    reviews {
        bigint id PK
        bigint product_id FK
        bigint order_id FK
        bigint user_id FK
        integer rating
        varchar content
        boolean hidden
        bigint hidden_by FK
    }
    fitting_appointments {
        bigint id PK
        bigint user_id FK
        bigint store_id FK
        date fit_date
        integer slot_hour
        varchar status
        bigint handled_by FK
    }
    fitting_items {
        bigint id PK
        bigint appointment_id FK
        bigint product_id FK
        varchar size
    }
    chat_conversations {
        bigint id PK
        bigint customer_id FK, UK
        bigint customer_last_read_id
        bigint store_last_read_id
    }
    chat_messages {
        bigint id PK
        bigint conversation_id FK
        bigint sender_id FK
        boolean from_store
        varchar content
        varchar message_type
        bigint product_id FK
    }
    products {
        bigint id PK
    }
    rental_orders {
        bigint id PK
    }
    stores {
        bigint id PK
    }
    users {
        bigint id PK
    }
    products ||--o{ wishlist_items : product_id
    users ||--o{ wishlist_items : user_id
    users |o--o{ reviews : hidden_by
    rental_orders ||--o{ reviews : order_id
    products ||--o{ reviews : product_id
    users ||--o{ reviews : user_id
    users |o--o{ fitting_appointments : handled_by
    stores ||--o{ fitting_appointments : store_id
    users ||--o{ fitting_appointments : user_id
    fitting_appointments ||--o{ fitting_items : appointment_id
    products ||--o{ fitting_items : product_id
    users ||--o| chat_conversations : customer_id
    chat_conversations ||--o{ chat_messages : conversation_id
    products |o--o{ chat_messages : product_id
    users ||--o{ chat_messages : sender_id
```

| Table | Description |
|---|---|
| `wishlist_items` | Products saved by a customer. |
| `reviews` | Product reviews, one per product per order. |
| `fitting_appointments` | Appointments to try clothes at the store. |
| `fitting_items` | Products chosen for a fitting. |
| `chat_conversations` | One conversation per customer with the store. |
| `chat_messages` | Messages of a conversation, text or product. |
