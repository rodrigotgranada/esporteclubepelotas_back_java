# Guia Rápido — Acesso à VPS, Banco Visual (DBeaver/pgAdmin), Storage e Deploy

> **Segurança:** Este arquivo não contém senhas, chaves privadas nem API Keys. Os segredos reais ficam exclusivamente no `.env.prod` dentro da VPS (`/opt/ecpelotas/deploy/.env.prod`) e na pasta `~/.ssh` do seu computador.

---

## 1. Dados do Servidor VPS (HostGator Ubuntu 22.04)
- **IP:** `143.95.183.21`
- **Porta SSH:** `22022` *(NÃO usa a porta 22)*
- **Usuário:** `root`
- **Pasta do projeto na VPS:** `/opt/ecpelotas` (`backend_java`, `frontend`, `deploy`)

### Atalho local no Windows (`~/.ssh/config`)
```sshconfig
Host pelotas-vps
    HostName 143.95.183.21
    Port 22022
    User root
    IdentityFile ~/.ssh/id_ed25519_pelotas
    IdentitiesOnly yes
    ServerAliveInterval 60
```
* **Terminal SSH:** `ssh pelotas-vps`
* **Antigravity IDE (Visual):** clique no ícone `><` (canto inferior esquerdo) -> **Connect to SSH Host...** -> **`pelotas-vps`** -> **Open Folder** `/opt/ecpelotas`.

---

## 2. Acesso Visual ao Banco de Dados PostgreSQL
O container `ecpelotas_postgres_prod` vincula a porta **`127.0.0.1:5432`** somente no loopback interno da VPS (fechada para a internet externa).

### Opção A — Direto no DBeaver (Túnel SSH integrado)
1. **Nova Conexão -> PostgreSQL -> Avançar**.
2. **Aba Principal (Main):**
   - **Host:** `localhost`
   - **Porta:** `5432`
   - **Banco de Dados:** `ecpelotas_prod`
   - **Usuário:** `ecpelotas_user`
   - **Senha:** *(valor de `POSTGRES_PASSWORD` em `/opt/ecpelotas/deploy/.env.prod`)*
3. **Aba SSH:**
   - Marcar **Usar Túnel SSH**
   - **Host/IP:** `143.95.183.21`
   - **Porta:** `22022`
   - **Usuário:** `root`
   - **Método de Autenticação:** `Public Key (Chave Pública)`
   - **Chave Privada:** `C:\Users\<seu-usuario>\.ssh\id_ed25519_pelotas`
4. Clicar em **Testar Conexão** -> **Concluir**.

### Opção B — Túnel SSH manual (pgAdmin 4 / DataGrip / qualquer cliente)
1. Deixe uma aba do PowerShell aberta rodando:
   ```powershell
   ssh -N -L 5435:127.0.0.1:5432 pelotas-vps
   ```
2. Conecte no seu cliente SQL usando:
   - **Host:** `localhost` | **Porta:** `5435`
   - **Banco:** `ecpelotas_prod` | **Usuário:** `ecpelotas_user` | **Senha:** *(do `.env.prod`)*

---

## 3. Onde Ficam as Imagens / Mídias (Sem Firebase)
Em produção na VPS (`STORAGE_PROVIDER=local`):
- **Armazenamento físico:** volume Docker persistente `ecpelotas_uploads` montado em `/app/uploads` dentro do container `ecpelotas_backend_prod` (no host Ubuntu: `/var/lib/docker/volumes/ecpelotas_uploads/_data/`).
- **Organização:** `/app/uploads/<pasta>/<UUID>-<arquivo>` (`news/`, `settings/`, `athletes/`, `idols/`, `sponsors/`, `stadium/`, `anthem/`, `users/` etc.).
- **URL salva no PostgreSQL:** `https://api.esporteclubepelotas.com.br/uploads/<pasta>/<UUID>-<arquivo>`, servida pelo Spring via `LocalMediaResourceConfig` (`/uploads/**`) atrás do Caddy.

---

## 4. Comandos Úteis na VPS
```bash
# Deploy completo (ou troque 'all' por 'backend' ou 'frontend')
cd /opt/ecpelotas/deploy
./deploy-prod.sh all
# (Enquanto estiver validando na branch develop:)
# DEPLOY_BRANCH=develop ./deploy-prod.sh all

# Status e logs dos containers
docker compose -f /opt/ecpelotas/deploy/docker-compose.prod.yml ps
docker compose -f /opt/ecpelotas/deploy/docker-compose.prod.yml logs -f backend
docker compose -f /opt/ecpelotas/deploy/docker-compose.prod.yml logs -f frontend

# Testar backup manual e envio por e-mail
/opt/ecpelotas/deploy/backup-vps.sh
/opt/ecpelotas/deploy/backup-email-monthly.sh
```

---

## 5. Passo a Passo de Migração para o Servidor e Domínio Oficial do Clube

Quando contratar a VPS definitiva do clube e apontar o domínio real (`<NOVO_DOMINIO>`, ex.: `ecpelotas.com.br`):

### Etapa 1 — Ajustes no código (somente se o domínio mudar de `esporteclubepelotas.com.br`)
1. No Frontend (`next.config.ts`), adicione `<NOVO_DOMINIO>` e `*.<NOVO_DOMINIO>` em `images.remotePatterns`.
2. Se quiser alinhar SEO/metadados padrão (mesmo `NEXT_PUBLIC_SITE_URL` já sobrescrevendo no build Docker), atualize os fallbacks em `robots.ts`, `sitemap.ts`, `layout.tsx` e `noticias/[slug]/page.tsx`.
3. Faça `commit` e `push` na branch `main`.

### Etapa 2 — Preparar a Nova VPS (Ubuntu 22.04/24.04 LTS)
1. Aponte a **Zona DNS** do `<NOVO_DOMINIO>` para o IP da nova VPS:
   - `@` (`<NOVO_DOMINIO>`) -> `A` -> `<IP_NOVA_VPS>`
   - `www` -> `CNAME <NOVO_DOMINIO>` ou `A -> <IP_NOVA_VPS>`
   - `api` (`api.<NOVO_DOMINIO>`) -> `A` -> `<IP_NOVA_VPS>`
   *(Preservar registros `MX`/`SPF`/`DKIM` do e-mail oficial do clube).*
2. Clone os repositórios em `/opt/ecpelotas` (`main`) e envie a pasta `deploy/`:
   ```bash
   mkdir -p /opt/ecpelotas && cd /opt/ecpelotas
   git clone -b main https://github.com/rodrigotgranada/esporteclubepelotas_back_java.git backend_java
   git clone -b main https://github.com/rodrigotgranada/esporteclubepelotas_front.git frontend
   ```
3. **Atenção à porta SSH da nova VPS:** verifique se o provedor novo usa porta `22` ou `22022` e rode:
   ```bash
   chmod +x /opt/ecpelotas/deploy/*.sh
   SSH_PORT=22 /opt/ecpelotas/deploy/setup-vps.sh   # troque 22 por 22022 se for o caso
   ```
4. Crie `/opt/ecpelotas/deploy/.env.prod` com `DOMAIN=<NOVO_DOMINIO>` e gere **novos segredos** (`openssl rand -base64 48` para `JWT_SECRET`, `APP_ENCRYPTION_SECRET`, `REVALIDATE_SECRET` e nova `POSTGRES_PASSWORD`). *(Obs.: se alterar `APP_ENCRYPTION_SECRET` ao migrar o banco, apenas salve novamente a senha/API key de e-mail em `/gestao/settings` após subir).*

### Etapa 3 — Migrar Banco de Dados + Imagens da VPS Atual para a Nova VPS
*(Pule para a Etapa 4 se a VPS do clube for começar com banco zerado).*

1. **Na VPS atual (`143.95.183.21`), gere um dump SQL texto e um pacote dos uploads:**
   ```bash
   docker exec ecpelotas_postgres_prod pg_dump -U ecpelotas_user -d ecpelotas_prod --clean --if-exists > /tmp/migracao_ecp.sql
   docker run --rm -v ecpelotas_uploads:/data:ro -v /tmp:/backup alpine:3.20 tar czf /backup/migracao_uploads.tar.gz -C /data .
   ```
2. **Se o domínio mudou**, troque apenas os prefixos HTTP das URLs antigas dentro do `.sql` (sem mexer em e-mails `@ecpelotas.com.br`):
   ```bash
   sed -i 's|https://api.esporteclubepelotas.com.br/uploads/|https://api.<NOVO_DOMINIO>/uploads/|g' /tmp/migracao_ecp.sql
   sed -i 's|https://esporteclubepelotas.com.br/|https://<NOVO_DOMINIO>/|g' /tmp/migracao_ecp.sql
   ```
3. **Transfira os 2 arquivos para a nova VPS** (via seu PC com `scp` ou direto de VPS para VPS):
   ```bash
   scp -P 22022 root@143.95.183.21:/tmp/migracao_ecp.sql root@143.95.183.21:/tmp/migracao_uploads.tar.gz ./
   scp migracao_ecp.sql migracao_uploads.tar.gz root@<IP_NOVA_VPS>:/tmp/
   ```
4. **Na Nova VPS, restaure o volume de imagens e o PostgreSQL:**
   ```bash
   docker volume create ecpelotas_uploads
   docker run --rm -v ecpelotas_uploads:/data -v /tmp:/backup alpine:3.20 tar xzf /backup/migracao_uploads.tar.gz -C /data

   cd /opt/ecpelotas/deploy
   docker compose -f docker-compose.prod.yml --env-file .env.prod up -d postgres
   # Aguarde o postgres ficar healthy e importe o banco:
   cat /tmp/migracao_ecp.sql | docker exec -i ecpelotas_postgres_prod psql -U ecpelotas_user -d ecpelotas_prod
   # Após subir o backend na Etapa 4, garanta permissão de escrita ao usuário appuser:
   # docker exec -u 0 ecpelotas_backend_prod chown -R appuser:appgroup /app/uploads
   rm -f /tmp/migracao_ecp.sql /tmp/migracao_uploads.tar.gz
   ```

### Etapa 4 — Subir Aplicações, SSL, E-mail e CI/CD na Nova VPS
1. Na nova VPS, compile e suba os serviços (importante rodar `--build` completo para o Next.js embutir `NEXT_PUBLIC_API_URL=https://api.<NOVO_DOMINIO>`):
   ```bash
   cd /opt/ecpelotas/deploy
   ./deploy-prod.sh all
   ```
2. **E-mails e Backup:**
   - Em `/gestao/settings` -> **E-mail**, configure o SMTP oficial do clube (ex.: Microsoft 365) ou o **Resend** com o domínio real verificado.
   - Configure `crontab -e` na nova VPS com `backup-vps.sh` (diário) e `backup-email-monthly.sh` (mensal).
3. **GitHub Actions CI/CD:** nos dois repositórios do GitHub (*Settings -> Secrets -> Actions*), atualize `VPS_HOST`, `VPS_PORT`, `VPS_USER` e `VPS_SSH_KEY` para apontar para a nova VPS.

