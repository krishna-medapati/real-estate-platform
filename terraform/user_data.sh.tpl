#!/bin/bash
# Runs once as root when the server first boots. Output goes to /var/log/primehaven-setup.log
set -eu
exec > /var/log/primehaven-setup.log 2>&1

# 2 GB swap so the Maven builds do not run out of memory
fallocate -l 2G /swapfile
chmod 600 /swapfile
mkswap /swapfile
swapon /swapfile
echo '/swapfile none swap sw 0 0' >> /etc/fstab

apt-get update -y
apt-get install -y git curl python3
curl -fsSL https://get.docker.com | sh

git clone --branch ${repo_branch} ${repo_url} /opt/primehaven
cd /opt/primehaven

cat > .env <<ENVEOF
DB_PASSWORD=${db_password}
JWT_SECRET=${jwt_secret}
ENVEOF
chmod 600 .env

COMPOSE_PARALLEL_LIMIT=2 docker compose up -d --build

# wait for the gateway, then load demo data
for i in $(seq 1 90); do
  code=$(curl -s -o /dev/null -w '%%{http_code}' -X POST http://localhost:8000/api/auth/login \
    -H 'Content-Type: application/json' -d '{"username":"x","password":"x"}' || true)
  [ "$code" != "000" ] && [ "$code" != "503" ] && [ "$code" != "502" ] && break
  sleep 10
done
sleep 20
bash deploy/seed.sh || true
echo "SETUP FINISHED"
