# EC2 Single-Instance Deployment

Deploy the [Live Algo Trading Platform](https://github.com/indreshkushwaha/RSP_Livealgo) on one AWS EC2 instance using two separate folders:

| Folder on EC2 | Purpose | Redeploy frequency |
|---------------|---------|-------------------|
| `/opt/trading-nginx` | Edge Nginx + HTTPS | Once (rarely) |
| `~/RSP_Livealgo` | App (Postgres + backend + frontend) | Every release |

**Domain:** https://livealgo.devroad.in  
**Repository:** https://github.com/indreshkushwaha/RSP_Livealgo  
**Branch:** `dev` (only branch deployed to production)

---

## Architecture

```text
Internet :443/:80
    └── trading_nginx  (/opt/trading-nginx)
            ├── /api/*  →  trading_backend:8080
            └── /*      →  trading_frontend:80

App stack (~/RSP_Livealgo — docker-compose.prod.yml):
    trading_backend  ──→  trading_postgres  (internal network only)
    trading_frontend
```

Both stacks share the Docker network `trading_edge`, created by the nginx stack.

---

## Prerequisites

1. **EC2 instance** — Ubuntu 22.04+ recommended, at least 2 vCPU / 4 GB RAM
2. **Security group** — inbound: **22** (SSH), **80** (HTTP), **443** (HTTPS)
3. **DNS** — A record: `livealgo.devroad.in` → EC2 public IP
4. **Git** installed on EC2:

```bash
sudo apt update && sudo apt install -y git
```

5. **Docker** installed on EC2:

```bash
curl -fsSL https://get.docker.com | sh
sudo usermod -aG docker $USER
# log out and back in so the docker group applies
```

---

## One-time setup

### Step 1 — Clone the repository (`dev` branch)

```bash
git clone -b dev https://github.com/indreshkushwaha/RSP_Livealgo.git ~/RSP_Livealgo
cd ~/RSP_Livealgo
git branch   # should show * dev
```

> The repository currently uses the **`dev`** branch only. Always clone and pull from `dev` on EC2.

---

### Step 2 — Nginx + SSL (`/opt/trading-nginx`)

Copy the nginx stack from the cloned repo into a stable location so app updates never touch it:

```bash
sudo mkdir -p /opt/trading-nginx
sudo cp -r ~/RSP_Livealgo/deploy/nginx/* /opt/trading-nginx/
sudo chown -R $USER:$USER /opt/trading-nginx
cd /opt/trading-nginx

cp .env.example .env
nano .env   # set CERT_EMAIL (DOMAIN is already livealgo.devroad.in)

docker compose up -d

chmod +x init-ssl.sh
./init-ssl.sh
```

Verify: open **https://livealgo.devroad.in** — a 502 response is OK until the app stack is running.

> **Note:** When nginx config changes are pushed to the repo, manually re-copy updated files:
> `sudo cp -r ~/RSP_Livealgo/deploy/nginx/conf/* /opt/trading-nginx/conf/` then `docker compose restart nginx`

---

### Step 3 — Application (`~/RSP_Livealgo`)

```bash
cd ~/RSP_Livealgo

cp .env.production.example .env.production
nano .env.production
# Required:
#   POSTGRES_PASSWORD  — strong password
#   KITE_API_KEY       — from https://developers.kite.trade/
#   KITE_API_SECRET    — from https://developers.kite.trade/
#   WS_ALLOWED_ORIGINS — https://livealgo.devroad.in (already set in example)

docker compose --env-file .env.production -f docker-compose.prod.yml up -d --build
```

Verify:

```bash
docker compose --env-file .env.production -f docker-compose.prod.yml ps
# all services should show healthy

curl -s https://livealgo.devroad.in/api/actuator/health
# {"status":"UP"}
```

Open **https://livealgo.devroad.in** in a browser to confirm the UI loads.

---

## App update (nginx untouched)

Pull the latest `dev` branch and rebuild containers:

```bash
cd ~/RSP_Livealgo
git fetch origin dev
git pull origin dev
docker compose --env-file .env.production -f docker-compose.prod.yml up -d --build
```

Postgres data and logs persist in Docker volumes across redeploys.

---

## Zerodha Kite configuration

In the [Kite developer portal](https://developers.kite.trade/), set the redirect URL to:

```text
https://livealgo.devroad.in/api/v1/broker/callback?userId=YOUR_USER_ID
```

Replace `YOUR_USER_ID` with the actual user UUID from your app.

---

## Useful commands

```bash
# App logs
cd ~/RSP_Livealgo
docker compose --env-file .env.production -f docker-compose.prod.yml logs -f backend

# Nginx logs
cd /opt/trading-nginx && docker compose logs -f nginx

# Restart a single app service
docker compose --env-file .env.production -f docker-compose.prod.yml restart backend

# Stop app (keeps database volume)
docker compose --env-file .env.production -f docker-compose.prod.yml down

# Stop nginx (only if needed)
cd /opt/trading-nginx && docker compose down

# Check current deployed commit
cd ~/RSP_Livealgo && git log -1 --oneline
```

---

## Troubleshooting

| Symptom | Fix |
|---------|-----|
| `network trading_edge not found` | Start nginx stack first: `cd /opt/trading-nginx && docker compose up -d` |
| 502 Bad Gateway | App stack not running or unhealthy — `docker compose --env-file .env.production -f docker-compose.prod.yml ps` |
| SSL cert failed | Confirm DNS A-record points to EC2 and port 80 is open; re-run `./init-ssl.sh` |
| WebSocket disconnects | Confirm `WS_ALLOWED_ORIGINS=https://livealgo.devroad.in` in `.env.production` |
| `git pull` on wrong branch | Run `git checkout dev && git pull origin dev` |
| Clone fails / empty repo | Ensure you use `-b dev`: `git clone -b dev https://github.com/indreshkushwaha/RSP_Livealgo.git` |

---

## Deployment checklist

- [ ] DNS A-record: `livealgo.devroad.in` → EC2 public IP
- [ ] EC2 security group: ports 22, 80, 443 open
- [ ] Docker installed, user in `docker` group
- [ ] Repo cloned: `git clone -b dev https://github.com/indreshkushwaha/RSP_Livealgo.git ~/RSP_Livealgo`
- [ ] Nginx + SSL running at `/opt/trading-nginx`
- [ ] `.env.production` filled in with DB password and Kite credentials
- [ ] App stack healthy: `curl https://livealgo.devroad.in/api/actuator/health`
- [ ] Kite redirect URL set to production callback URL
