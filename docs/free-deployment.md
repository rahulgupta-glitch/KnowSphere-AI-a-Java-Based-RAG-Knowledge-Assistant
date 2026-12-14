# Deploying for free (no domain to buy)

Both options below cost nothing. Neither changes the app. Read "What free does and does not include" first.

## What free does and does not include
* **Hosting** can be free (options A and B).
* **The Gemini API** is free only within strict limits. The Google AI Studio *Rate Limit* page shows them per model: the free tier allows roughly **20 requests per day per model** for the Flash models, so a free deployment supports only a handful of questions a day.
  Stretch it with `LLM_FALLBACK_MODELS` (each model has its own daily allowance), `REWRITE_WITH_LLM=false` (the default; saves one call per follow-up), and by not re-running the smoke test or evaluation. For real use, enable billing in AI Studio and set a budget alert.
* On the free tier Google may use your prompts to improve its products. Do not upload confidential documents.
* **Anyone with your link can create an account** and spend your quota. Share the link only with people you trust, and stop the tunnel/VM when you are not demonstrating.

## Option A: free public link from your own PC (10 minutes, no account, no card)
Good for demos, interviews and showing friends. Needs Docker Desktop running and your PC awake.

1. Make sure the app works locally (`docker compose up -d`, then Admin → System check is all OK, using strong passwords in `.env`).
2. From the project folder:
   ```powershell
   docker compose -f docker-compose.yml -f docker-compose.tunnel.yml up -d --build
   docker compose logs tunnel | Select-String "trycloudflare.com"
   ```
   The second command prints a link like `https://something-random.trycloudflare.com`. Open it from any device (it has HTTPS).
3. If nothing prints, wait 10 seconds and run the second command again.
4. **Stop sharing:** `docker compose -f docker-compose.yml -f docker-compose.tunnel.yml stop tunnel`. The link dies immediately. Starting it again gives a *new* link.

Limits: the link changes on restart, stops when your PC sleeps, and Cloudflare provides quick tunnels for testing, without guarantees.

## Option B: always-on and free (Oracle Cloud "Always Free" VM + a free DuckDNS name)
Gives you a permanent address with real HTTPS. It needs a one-time credit-card *verification* with Oracle (you are not charged while you stay within Always Free), and free VMs are sometimes unavailable in a region; if so, try again later or choose another region.

1. **Create the VM** (cloud.oracle.com → Compute → Create instance): image *Ubuntu 24.04*, shape *VM.Standard.A1.Flex* (Ampere ARM, Always Free eligible) with **2 OCPU and 12 GB RAM**, download the SSH key, note the **public IP**.
2. **Open the web ports** in Oracle: VCN → Security List → add ingress rules for TCP **80** and **443** from `0.0.0.0/0`.
3. **Free name:** go to duckdns.org, sign in, create a subdomain (e.g. `knowsphere-rahul`), and set its IP to the VM's public IP. Your domain is now `knowsphere-rahul.duckdns.org`.
4. **On the VM** (`ssh -i your-key ubuntu@PUBLIC_IP`):
   ```bash
   curl -fsSL https://get.docker.com | sudo sh && sudo usermod -aG docker $USER && newgrp docker
   # Oracle's Ubuntu image also blocks ports in the VM's own firewall:
   sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 80 -j ACCEPT
   sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 443 -j ACCEPT
   sudo apt-get install -y iptables-persistent && sudo netfilter-persistent save
   ```
5. **Copy the project** from your PC (zip it *without* `.env`), then on the VM unzip it, e.g.
   `scp -i your-key knowsphere.zip ubuntu@PUBLIC_IP:~` then `unzip knowsphere.zip && cd knowsphere-rag-assistant`.
6. **Configure:** `cp .env.example .env && nano .env`. Fill the secrets (new, strong values; `openssl rand -base64 24`) and set
   ```
   DOMAIN=knowsphere-rahul.duckdns.org
   ACME_EMAIL=you@example.com
   APP_BIND=127.0.0.1
   CORS_ORIGINS=https://knowsphere-rahul.duckdns.org
   ```
7. **Start:** `docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build` (first build takes several minutes on ARM). Caddy fetches the HTTPS certificate automatically.
8. **Check:** open `https://knowsphere-rahul.duckdns.org`, sign in, run Admin → System check, then run the smoke test against that address.
9. **Keep it healthy:** daily `scripts/backup.sh` (cron), and update with `git pull` or by copying new files, then re-run step 7.

## Other free hosts
Free web-hosting tiers (Render, Railway, Fly.io and similar) usually have too little memory for a Java service plus PostgreSQL with pgvector, or sleep when idle, so I do not recommend them for this project.
