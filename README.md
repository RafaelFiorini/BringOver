# BringOver — Real Estate CRM & Lead Automation

Sistema multi-plataforma de gestão, distribuição automática e automação de leads imobiliários.

## Arquitetura & Stack
- **Backend (`backend/`):** Java 21 + Spring Boot 3.4 (`app.bringover`), MySQL 8.0 + Flyway (migrations `V1` a `V9`)
- **Web Admin & CRM (`web-frontend/`):** React 18 + TypeScript + Vite 6 + Tailwind CSS (Nginx na porta `3000`)
- **App Mobile (`mobile-app/`):** React Native + Expo SDK 52 + Expo Router + TypeScript (preview Web na porta `8082` + suporte nativo iPhone/iOS e Android)
- **Autenticação & RBAC:** JWT (access + refresh token), controle por perfil (`ADMIN`, `MANAGER`, `BROKER`) e permissões por tela via `RbacDataSeeder`
- **Ingestão Multi-Canal:**
  - Cadastro manual (apenas **nome** e **telefone** obrigatórios)
  - Formulário Web público (`POST /api/public/leads/web-form` com `X-API-Key`)
  - Planilhas **CSV (`,` ou `;`), XLS e XLSX** com preview de cabeçalhos e mapeamento dinâmico de colunas
  - **XML de Portais Imobiliários** (ZAP / VivaReal / OLX) com proteção XXE
  - Webhooks **Meta Lead Ads** (`X-Hub-Signature-256`) e **Google Ads Lead Form** (`google_key`)
- **Duplicidades sem bloqueio:** telefones normalizados em E.164 (`libphonenumber`); cadastros com mesmo telefone/e-mail (comum entre casais/famílias) são aceitos normalmente e recebem alerta revisável (`SAME_HOUSEHOLD`, `SAME_PERSON`, `DIFFERENT_PERSON`)
- **Motor Dinâmico de Regras & Automações:**
  - Roteamento configurável em JSON (`ROUND_ROBIN`, `WEIGHTED`, `TERRITORY`, `MANUAL_QUEUE`) respeitando disponibilidade (`ONLINE`/`BUSY`/`OFFLINE`), limite `max_uncontacted_leads` e expediente
  - Monitor de **SLA configurável** com reatribuição automática e escalonamento para gerente
  - Scanner de **inatividade com cadência multi-etapas** (ex.: 7 dias → 30 dias → 60 dias) respeitando janela comercial (`09:00`–`19:00`)
  - **WhatsApp Cloud API** (disparo de templates HSM com retry/backoff + webhook de respostas e status de entrega/leitura)
  - Notificações em tempo real via **SSE** (`GET /api/notifications/stream`) + interface pronta para Push (FCM/APNs)
- **Analytics & Relatórios:** funil por status, ranking de corretores/SLA e exportação de relatórios de leads com status em **JSON, CSV e XLSX**

---

## Como rodar localmente (100% via Docker)

Não é necessário instalar Java nem Maven na máquina local.

1. Crie o arquivo `.env` a partir do modelo:
   ```bash
   cp .env.example .env
   ```
2. Suba o MySQL 8 e o Backend:
   ```bash
   docker compose up --build -d
   ```
3. Endpoints principais locais:
   - **Web CRM (Desktop):** http://localhost:3000
   - **App Mobile (Preview Web):** http://localhost:8082
   - **Swagger UI:** http://localhost:8081/swagger-ui.html
   - **OpenAPI JSON:** http://localhost:8081/v3/api-docs
   - **Health Check:** http://localhost:8081/actuator/health
   - **Admin inicial (dev):** `admin@bringover.app` / `Admin@123456` *(altere via `.env` antes de ir para produção)*

---

## Como testar o App Mobile no iPhone (via Expo Go + Docker)

Sem precisar instalar Node nem ter Mac:

1. Instale o app gratuito **Expo Go** na App Store do seu iPhone.
2. Com o backend já rodando (`docker compose up -d`), suba o servidor interativo do Expo em Docker (conectado na mesma rede Wi-Fi do iPhone):
   ```powershell
   docker run --rm -it -p 8083:8083 `
     -v "${PWD}/mobile-app:/workspace" `
     -w /workspace node:22-alpine `
     sh -c "npm install --no-audit --no-fund && npx expo start --port 8083 --tunnel"
   ```
3. Aponte a câmera do iPhone para o **QR Code** exibido no terminal para abrir o app no Expo Go.
4. Na tela de login do app, toque em **"Configurar servidor (iPhone / LAN)"** e informe o IP da sua máquina com a porta `8081` (ex.: `http://192.168.0.10:8081`).
5. **Publicação na App Store / TestFlight (sem Mac):** utilize o **EAS Build** (`npx eas-cli build --platform ios`), que compila o `.ipa` na nuvem da Expo usando o `bundleIdentifier` `app.bringover.crm` já configurado em `mobile-app/app.json`.

---

## Rodando os testes automatizados via Docker

```bash
docker run --rm \
  -v "${PWD}/backend:/workspace" \
  -v bringover-m2:/root/.m2 \
  -w /workspace \
  maven:3.9.9-eclipse-temurin-21-alpine \
  mvn test -B
```

---

## Principais Grupos de Endpoints

| Módulo | Rotas Base |
| :--- | :--- |
| Autenticação | `POST /api/auth/login`, `POST /api/auth/refresh`, `GET /api/auth/me` |
| Permissões RBAC | `GET /api/permissions/me`, `GET /api/permissions/matrix` |
| Usuários & Turnos | `GET/POST /api/users`, `PATCH /api/users/{id}`, `PATCH /api/users/{id}/availability`, `PATCH /api/users/{id}/status` |
| Leads & Timeline | `GET/POST /api/leads`, `GET/PATCH /api/leads/{id}`, `PATCH /api/leads/{id}/status`, `PATCH /api/leads/{id}/assign`, `GET/POST /api/leads/{id}/interactions`, `PATCH /api/leads/{id}/duplicates/{matchId}` |
| Importação em Lote | `POST /api/leads/import/spreadsheet/preview`, `POST /api/leads/import/spreadsheet`, `POST /api/leads/import/xml` |
| Ingestão Pública & Webhooks | `POST /api/public/leads/web-form`, `GET/POST /api/webhooks/meta/leads`, `GET/POST /api/webhooks/meta/whatsapp`, `POST /api/webhooks/google-ads` |
| Motor de Regras | `GET/POST /api/rules`, `PATCH/DELETE /api/rules/{id}`, `POST /api/leads/{id}/route` |
| Automações & SSE | `GET /api/automations/jobs`, `POST /api/automations/jobs/{id}/cancel`, `POST /api/automations/run/{sla\|inactivity\|whatsapp}`, `GET /api/notifications/stream` |
| Analytics & Relatórios | `GET /api/analytics/overview`, `GET /api/analytics/brokers`, `GET /api/reports/leads`, `GET /api/reports/leads/export?format=csv\|xlsx` |

---

## CI/CD (GitHub Actions)

O workflow [.github/workflows/ci-deploy.yml](.github/workflows/ci-deploy.yml) executa testes (`mvn test`) e valida o build Docker em todo push/PR para `main`.  
Para habilitar o deploy automático na VPS OCI, configure no repositório GitHub:
- **Variable:** `OCI_DEPLOY_ENABLED=true`
- **Secrets:** `OCI_HOST`, `OCI_USER`, `OCI_SSH_KEY`, `OCI_APP_DIR`
