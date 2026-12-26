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
