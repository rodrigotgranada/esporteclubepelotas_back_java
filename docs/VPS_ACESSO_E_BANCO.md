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

## 5. Passo a Passo de Migração para o Servidor e Domínio Oficial do Clube (`ecpelotas.com.br`)

Quando contratar a nova **VPS HostGator (Ubuntu + Docker, porta SSH `22022`)** para o clube e apontar **`ecpelotas.com.br`**:

### Etapa 1 — Código & DNS (Atenção Crítica ao E-mail `@ecpelotas.com.br`)
1. **`next.config.ts`:** `ecpelotas.com.br` e `*.ecpelotas.com.br` já estão liberados em `images.remotePatterns`.
   *(Recomendado antes de dar merge final na `main`: alinhar o domínio fallback em `robots.ts`, `sitemap.ts`, `layout.tsx`, `noticias/[slug]/page.tsx` e `NewsSocialShareBar.tsx`, embora `NEXT_PUBLIC_SITE_URL=https://ecpelotas.com.br` no build Docker já sobrescreva tudo).*
2. **Como fazer o apontamento DNS SEM derrubar os e-mails do clube:**
   - Hoje o DNS e os e-mails de `ecpelotas.com.br` estão hospedados no **`cronos-painel.com`** (`ns1/ns2/ns3.cronos-painel.com`, IP atual `177.153.208.9`, MX `mx.a/b/c/d.cronos-painel.com`, SPF `v=spf1 include:_spf.cronos-painel.com ?all`).
   - **Regra de ouro:** **NÃO troque os Nameservers (`NS` no Registro.br) direto** sem antes clonar todos os registros `MX`, `TXT` (SPF/DKIM) e subdomínios de e-mail (`webmail`/`imap`/`smtp`/`pop`) — senão o clube para de receber e-mails na hora!
   - **Forma mais segura:** acesse a Zona DNS atual no `cronos-painel.com` e altere/crie **somente os registros do portal**:
     - `@` (`ecpelotas.com.br`) -> `A` -> `<IP_NOVA_VPS>`
     - `www` -> `CNAME ecpelotas.com.br` *(ou `A -> <IP_NOVA_VPS>`)*
     - `api` (`api.ecpelotas.com.br`) -> `A` -> `<IP_NOVA_VPS>`
   *(Se decidirem no futuro centralizar o DNS na HostGator/Cloudflare, copie primeiro os 4 registros `MX` + `TXT` do Cronos Painel para a nova Zona DNS e só depois troque o `NS` no Registro.br).*

### Etapa 2 — Preparar a Nova VPS HostGator (Porta SSH `22022`)
1. Clone os repositórios (`main`) e copie a pasta `deploy/` para `/opt/ecpelotas`:
   ```bash
   mkdir -p /opt/ecpelotas && cd /opt/ecpelotas
   git clone -b main https://github.com/rodrigotgranada/esporteclubepelotas_back_java.git backend_java
   git clone -b main https://github.com/rodrigotgranada/esporteclubepelotas_front.git frontend
   ```
   *(Do seu PC: `scp -P 22022 -r c:\Projetos\EsporteClubePelotas\deploy root@<IP_NOVA_VPS>:/opt/ecpelotas/`)*
2. Execute o setup inicial (já libera porta SSH **`22022`**, `80`, `443`, cria 2 GB de Swap e instala Docker):
   ```bash
   chmod +x /opt/ecpelotas/deploy/*.sh
   /opt/ecpelotas/deploy/setup-vps.sh
   ```
3. Crie `/opt/ecpelotas/deploy/.env.prod` baseado em `.env.prod.example` com:
   - `DOMAIN=ecpelotas.com.br`
   - Novos segredos gerados com `openssl rand -base64 48` (`JWT_SECRET`, `APP_ENCRYPTION_SECRET`, `REVALIDATE_SECRET`) e nova `POSTGRES_PASSWORD`.
   - *(Importante: se escolher Opção A abaixo e já existir configuração de e-mail salva no banco antigo, re-salve a senha SMTP/Resend em `/gestao/settings` após subir caso tenha alterado `APP_ENCRYPTION_SECRET`).*

### Etapa 3 — Escolha como Inicializar o Banco e as Imagens na Nova VPS

#### Opção A — Migrar Tudo que Foi Cadastrado na VPS Particular (`esporteclubepelotas.com.br` -> `ecpelotas.com.br`)
1. **Na VPS particular atual (`143.95.183.21`), exporte banco SQL + pasta de uploads:**
   ```bash
   docker exec ecpelotas_postgres_prod pg_dump -U ecpelotas_user -d ecpelotas_prod --clean --if-exists > /tmp/migracao_ecp.sql
   docker run --rm -v ecpelotas_uploads:/data:ro -v /tmp:/backup alpine:3.20 tar czf /backup/migracao_uploads.tar.gz -C /data .
   ```
2. **Atualize dentro do SQL apenas os links HTTP antigos das fotos/áudios para `ecpelotas.com.br` (sem tocar em e-mails):**
   ```bash
   sed -i 's|https://api.esporteclubepelotas.com.br/uploads/|https://api.ecpelotas.com.br/uploads/|g' /tmp/migracao_ecp.sql
   sed -i 's|https://esporteclubepelotas.com.br/|https://ecpelotas.com.br/|g' /tmp/migracao_ecp.sql
   ```
3. **Transfira para a nova VPS** (passando pelo seu PC):
   ```powershell
   scp -P 22022 root@143.95.183.21:/tmp/migracao_ecp.sql root@143.95.183.21:/tmp/migracao_uploads.tar.gz .
   scp -P 22022 migracao_ecp.sql migracao_uploads.tar.gz root@<IP_NOVA_VPS>:/tmp/
   ```
4. **Na Nova VPS, restaure o volume de uploads e importe o banco antes de subir Backend/Frontend:**
   ```bash
   docker volume create ecpelotas_uploads
   docker run --rm -v ecpelotas_uploads:/data -v /tmp:/backup alpine:3.20 tar xzf /backup/migracao_uploads.tar.gz -C /data

   cd /opt/ecpelotas/deploy
   docker compose -f docker-compose.prod.yml --env-file .env.prod up -d postgres
   sleep 8
   cat /tmp/migracao_ecp.sql | docker exec -i ecpelotas_postgres_prod psql -U ecpelotas_user -d ecpelotas_prod
   rm -f /tmp/migracao_ecp.sql /tmp/migracao_uploads.tar.gz
   ```
5. Suba o restante (`cd /opt/ecpelotas/deploy && ./deploy-prod.sh all`) e garanta permissão de escrita ao container Java nas mídias restauradas:
   ```bash
   docker exec -u 0 ecpelotas_backend_prod chown -R appuser:appgroup /app/uploads
   ```

#### Opção B — Subida Limpa do Zero na Nova VPS
1. Pule toda a transferência da Opção A e rode direto na nova VPS:
   ```bash
   cd /opt/ecpelotas/deploy
   ./deploy-prod.sh all
   ```
2. As migrations do Flyway criam o schema vazio + módulos/cargos padrão automaticamente; depois basta criar o usuário `OWNER` inicial no banco ou cadastrar via `/gestao`.

### Etapa 4 — Pós-Subida na Nova VPS (`ecpelotas.com.br`)
1. **E-mails do Portal (`/gestao/settings` -> Aba E-mail):** configure pelo Painel Gestão usando **Resend** (adicionando o domínio `ecpelotas.com.br` no painel do Resend e inserindo os registros DKIM no Cronos Painel) **ou** usando **SMTP Personalizado** com as credenciais da conta `@ecpelotas.com.br`.
2. **Crontab:** agende `backup-vps.sh` (diário) e `backup-email-monthly.sh` (mensal) via `crontab -e`.
3. **GitHub Actions CI/CD:** atualize `VPS_HOST`, `VPS_PORT` (`22022`), `VPS_USER` e `VPS_SSH_KEY` nos dois repositórios do GitHub.

---

## 6. Prompt Pronto para Colar em um Novo Chat na Migração Oficial

Copie o bloco abaixo, preencha os campos entre `<...>` no final e cole em uma nova conversa no Antigravity:

````text
Olá! Preciso fazer a migração definitiva do Portal do Esporte Clube Pelotas da minha VPS particular para a VPS oficial do clube com o domínio real `ecpelotas.com.br`.

Leia primeiro os arquivos de contexto do workspace:
1. `.agents/AGENTS.md` (regras globais e quality gate obrigatório)
2. `backend_java/docs/VPS_ACESSO_E_BANCO.md` (principalmente a Seção 5 — Migração Oficial)
3. `deploy/README_VPS.md`, `deploy/docker-compose.prod.yml`, `deploy/setup-vps.sh`, `deploy/deploy-prod.sh` e `deploy/.env.prod.example`
4. `frontend/next.config.ts`, `frontend/src/app/robots.ts`, `frontend/src/app/sitemap.ts`, `frontend/src/app/layout.tsx`, `frontend/src/app/noticias/[slug]/page.tsx`, `frontend/src/features/news/ui/components/NewsSocialShareBar.tsx` e `frontend/src/shared/hooks/useEnvironmentBadge.ts`

Contexto da arquitetura atual (VPS particular / vitrine):
- Stack: Frontend Next.js (`standalone`) + Backend Java 17 / Spring Boot 3 + PostgreSQL 17 + Caddy (HTTPS automático) + Storage Local em disco (`/app/uploads` no volume Docker `ecpelotas_uploads`, sem Firebase).
- Multirepo no GitHub (`rodrigotgranada/esporteclubepelotas_back_java` e `rodrigotgranada/esporteclubepelotas_front`).
- VPS atual (origem): HostGator Ubuntu, IP `143.95.183.21`, porta SSH `22022`, atalho local `pelotas-vps`, domínio provisório `esporteclubepelotas.com.br`.
- Domínio oficial de destino: `ecpelotas.com.br` (e `api.ecpelotas.com.br`).
- Atenção crítica ao DNS oficial: o DNS/e-mail de `ecpelotas.com.br` usa `cronos-painel.com` (`ns1/ns2/ns3.cronos-painel.com`, MX `mx.a/b/c/d.cronos-painel.com`, SPF `v=spf1 include:_spf.cronos-painel.com ?all`). NÃO devemos perder nem quebrar os registros MX/TXT de e-mail do clube ao apontar `@`, `www` e `api`.

O que preciso que você faça comigo passo a passo:
1. Revisar e alinhar eventuais fallbacks restantes no código de `esporteclubepelotas.com.br` para `ecpelotas.com.br`, rodar o Quality Gate (`./mvnw compile -DskipTests` / `npm run lint` + `npm run build`) e preparar a branch `main` + `deploy/`.
2. Me guiar na configuração de DNS sem derrubar os e-mails `@ecpelotas.com.br`.
3. Configurar a nova VPS (Swap 2GB, UFW, Docker, `.env.prod` com novos segredos).
4. Executar a estratégia escolhida abaixo para banco + imagens (`/app/uploads`), garantindo substituição segura apenas dos links HTTP antigos (`https://api.esporteclubepelotas.com.br/uploads/` -> `https://api.ecpelotas.com.br/uploads/`) e permissão do `appuser` no volume, sem alterar `MX`/e-mails.
5. Subir tudo com HTTPS válido, configurar `cron` de backup diário + backup mensal por e-mail e validar login `/adm/login` + `/gestao` + GitHub Actions CI/CD.

Dados desta migração (preencher antes de enviar):
- IP da nova VPS oficial: <COLOQUE_O_IP_AQUI>
- Provedor / Porta SSH da nova VPS: <EX: HostGator Ubuntu, porta 22022>
- Banco e Imagens: <ESCOLHA: Migrar tudo da VPS 143.95.183.21 OU Começar banco zerado>
- Onde vamos editar o DNS de ecpelotas.com.br: <EX: no painel cronos-painel.com OU vamos migrar zona DNS para HostGator/Cloudflare>
- Disparo de e-mails do portal no Gestão: <EX: SMTP @ecpelotas.com.br OU Resend>
````


