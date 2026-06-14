#!/usr/bin/env bash
# =============================================================
# init-ssl.sh — Obtain Let's Encrypt certificate (first-time setup)
# =============================================================
# Prerequisites:
#   - DNS A-record for livealgo.devroad.in points to this EC2 instance
#   - EC2 security group allows inbound ports 80 and 443
#
# Usage:
#   cd /opt/trading-nginx
#   cp .env.example .env && nano .env
#   docker compose up -d
#   chmod +x init-ssl.sh && ./init-ssl.sh
# =============================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

if [[ ! -f .env ]]; then
  echo "ERROR: .env not found. Copy .env.example to .env and set CERT_EMAIL."
  exit 1
fi

# shellcheck disable=SC1091
source .env

DOMAIN="${DOMAIN:-livealgo.devroad.in}"
EMAIL="${CERT_EMAIL:?Set CERT_EMAIL in .env}"

if [[ -f "certbot/conf/live/${DOMAIN}/fullchain.pem" ]]; then
  echo "Certificate already exists for $DOMAIN — skipping issuance."
  docker compose up -d
  exit 0
fi

echo "==> Step 1: Start nginx with HTTP-only config (ACME webroot)"
cp conf/nginx.conf conf/nginx.conf.https.bak
cp conf/nginx.init.conf conf/nginx.conf
docker compose up -d --force-recreate nginx

echo "==> Step 2: Request certificate from Let's Encrypt"
mkdir -p certbot/conf certbot/www
docker compose run --rm certbot certonly \
  --webroot \
  --webroot-path /var/www/certbot \
  --email "$EMAIL" \
  --agree-tos \
  --no-eff-email \
  -d "$DOMAIN"

echo "==> Step 3: Switch to HTTPS config and restart nginx"
mv conf/nginx.conf.https.bak conf/nginx.conf
docker compose up -d --force-recreate nginx

echo ""
echo "SSL certificate obtained for $DOMAIN"
echo "Verify: https://$DOMAIN"
