# AuctoBid Production Deployment Guide (Dual Setup with WinBid)

This guide deploys **AuctoBid** independently alongside your existing **WinBid** production services without modifying WinBid's Vercel project, Railway Node.js backend, or `winbid_db` database.

---

## 1. Railway MySQL Database Setup (`auctobid_db`)
1. Open **MySQL Workbench** and connect to your existing **Railway MySQL** instance using its public `MYSQLHOST`, `MYSQLPORT`, `root` user, and `MYSQLPASSWORD`.
2. Open [`database-setup.sql`](database-setup.sql), replace `REPLACE_WITH_STRONG_PASSWORD` with a strong password for `auctobid_user`, and execute it.
3. Run [`database-verification.sql`](database-verification.sql) to confirm:
   - Both `winbid_db` and `auctobid_db` exist.
   - `auctobid_db` has all 6 tables (`users`, `auctions`, `auction_images`, `bids`, `watchlists`, `notifications`).
   - `auctobid_user` only has `SELECT, INSERT, UPDATE, DELETE` on `auctobid_db.*`.

---

## 2. Deploy Spring Boot Backend on Railway (`server/`)
1. In your Railway dashboard, create a **New Service** → **GitHub Repo** → select **`Madhan-mdn/AuctoBid`**.
2. Go to **Settings → Source → Root Directory** and set it to **`server`**.
   - Railway automatically detects `server/Dockerfile` and `server/railway.json` (`/api/health` healthcheck).
3. Go to **Variables** and add:

| Variable | Required | Value / Format |
| :--- | :---: | :--- |
| `SPRING_PROFILES_ACTIVE` | Yes | `production` |
| `DB_URL` | Yes | `jdbc:mysql://<MYSQLHOST>:<MYSQLPORT>/auctobid_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` |
| `DB_USERNAME` | Yes | `auctobid_user` |
| `DB_PASSWORD` | Yes | `<auctobid_user password>` |
| `JWT_SECRET` | Yes | `<new random 32+ char secret (different from WinBid)>` |
| `JWT_EXPIRES_IN` | Optional | `7d` |
| `CLIENT_URL` | Yes | `https://<your-auctobid-vercel-domain>` *(no trailing slash; update after Vercel deploy)* |
| `CLOUDINARY_CLOUD_NAME` | Yes | `<your Cloudinary cloud name>` |
| `CLOUDINARY_API_KEY` | Yes | `<your Cloudinary API key>` |
| `CLOUDINARY_API_SECRET` | Yes | `<your Cloudinary API secret>` |

4. Generate a **Public Domain** in Railway (**Settings → Networking → Generate Domain**), e.g., `https://auctobid-api.up.railway.app`.

---

## 3. Verify Backend Health
Open `https://<your-auctobid-railway-domain>/api/health` in your browser. Expect:
```json
{
  "success": true,
  "service": "auctobid-api",
  "status": "ok",
  "environment": "production"
}
```

---

## 4. Deploy React Frontend on Vercel (`client/`)
1. In [vercel.com](https://vercel.com), click **Add New… → Project** and import **`Madhan-mdn/AuctoBid`**.
2. Set **Root Directory** to **`client`**.
   - Framework Preset: **Vite**
   - Build Command: `npm run build`
   - Output Directory: `dist`
3. Under **Environment Variables**, add:

| Variable | Required | Value |
| :--- | :---: | :--- |
| `VITE_API_URL` | Yes | `https://<your-auctobid-railway-domain>/api` |

   *(No separate WebSocket variable is needed—`client/src/services/socket.js` automatically converts `https://.../api` to `wss://.../ws`.)*

4. Click **Deploy**, copy your new Vercel URL (e.g., `https://auctobid-app.vercel.app`), and set `CLIENT_URL=https://auctobid-app.vercel.app` in your **Railway AuctoBid** service (no trailing slash).

---

## 5. Cloudinary Isolation
AuctoBid uploads to `auctobid/auctions/` while WinBid uploads to `winbid/auctions/` on the same Cloudinary account. No extra Cloudinary configuration is needed.

---

## 6. Final Production Verification
- **AuctoBid:** Verify homepage, registration/login, auction creation with Cloudinary image upload, bidding, watchlist, notifications, and STOMP `wss://.../ws` connection.
- **WinBid:** Verify `https://winbid-theta.vercel.app` and `https://winbid-production.up.railway.app/api/health` continue operating normally with `winbid_db` untouched.
