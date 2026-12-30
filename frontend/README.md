# RentWear frontend

The web app for customers, staff and admins. It uses React 18, React Router 6 and Vite 5. All data comes from the
backend API.

## Run locally

Start the backend first (see [../backend/README.md](../backend/README.md)). Then:

```bash
cd frontend
npm run dev
```

`npm run dev` installs the packages, then starts the app at http://localhost:5173.

| Command | What it does |
|---|---|
| `npm run dev` | Start the development server |
| `npm run build` | Build to `dist/` |
| `npm run preview` | Serve the built app locally |

There are no automated frontend tests.

## Environment variables

| Name | Default | Meaning |
|---|---|---|
| `VITE_API_BASE_URL` | `http://localhost:8080/api` | Address of the backend API, including `/api` |

To change it, copy `.env.example` to `.env.local` and edit the value.

If the frontend runs on another address than `http://localhost:5173`, add that address to `CORS_ALLOWED_ORIGINS` in the
backend.

## Folders

```
index.html
vercel.json        Vercel: send all paths to index.html, security headers
public/banners/    banner images
design/            static HTML design of the home page, not used by the app
src/
  main.jsx         entry point and providers
  App.jsx          all routes
  api/             client.js: calls the API, adds the token, handles errors
  auth/            signed-in user, route guards by role
  cart/            cart state
  wishlist/        wishlist state
  chat/            chat polling and state
  layouts/         customer layout, staff and admin layout
  pages/           one file per page, grouped by area
  components/      shared parts, grouped by area
  data/            footer text and home page banners
  utils/           dates, money, labels, form checks
  styles/          CSS files
```

## Routes

Routes are in [src/App.jsx](src/App.jsx). The backend checks the role again on every API call.

**Everyone**

| Path | Page |
|---|---|
| `/` | Home |
| `/products` | Product list with filters |
| `/products/:slug` | Product detail |
| `/about`, `/faq`, `/policy` | Information pages |
| `/reset-password` | Set a new password from the email link |
| `/orders` | Redirects to `/account/rentals` |

**Only when signed out**

| Path | Page |
|---|---|
| `/login`, `/register`, `/forgot-password` | Sign in, create an account, ask for a reset link |

**Any signed-in user**

| Path | Page |
|---|---|
| `/account/profile` | Profile and measurements |
| `/account/password` | Change password |

**Customer**

| Path | Page |
|---|---|
| `/cart` | Cart |
| `/checkout` | Checkout |
| `/payment/:orderId` | Choose how to pay |
| `/payment/:orderId/result` | Payment result |
| `/account/rentals`, `/account/rentals/:id` | My orders, order detail |
| `/account/wishlist` | Wishlist |
| `/account/fittings` | My fittings |
| `/account/messages` | Chat with the store |
| `/fitting` | Book a fitting |

**Staff and admin**

| Path | Page |
|---|---|
| `/staff` | Work of the day |
| `/staff/orders`, `/staff/orders/:id` | Orders, order detail |
| `/staff/walk-in` | Create an order at the counter |
| `/staff/messages` | Customer chat |
| `/staff/fittings` | Fittings |
| `/staff/customers`, `/staff/customers/:id` | Customers, customer detail |
| `/staff/inventory` | Physical pieces |
| `/staff/timeline` | Booking calendar |
| `/staff/maintenance` | Cleaning and repair |
| `/staff/products`, `/staff/products/new`, `/staff/products/:id/edit` | Products, create, edit |
| `/staff/products/:id/media` | Product photos and videos |

**Admin**

| Path | Page |
|---|---|
| `/admin` | Dashboard |
| `/admin/accounts`, `/admin/accounts/:id` | Accounts, account detail |
| `/admin/payments` | Payments and refunds |
| `/admin/settings` | Rental rules |
| `/admin/catalog` | Categories and occasions |
| `/admin/size-charts` | Size charts |
| `/admin/reviews` | Reviews |
| `/admin/vouchers` | Vouchers |
| `/admin/audit-logs` | Audit log |
