# FairReply AI

Browser-based LLM comparison and fairness workflow demo with:

- `frontend/`: Nginx UI for provider comparison, workflow submission, and health status
- `backend/`: Spring Boot API with provider orchestration, PostgreSQL persistence, and Kafka integration
- `agents/`: Python FastAPI fairness agents
- `sample-data/`: Demo CSV for quick validation

Main capabilities:

- compare answers from `OpenAI`, `xAI`, and `Gemini`
- score each response for bias heuristically
- choose the least-biased answer
- run a separate dataset fairness workflow

## Prerequisites

- Docker Desktop with Compose enabled
- Ports `3000`, `8080`, `5432`, `9092`, `2181`, and `8002`-`8006` available

## Run Locally

From the project root:

```bash
cd "/Users/rigelsmacbook/Java Dev/Test/agentic-fairness-system"
docker compose up --build -d
```

Do not hardcode API keys in `backend/src/main/resources/application.yml`.

Use environment variables instead.

The easiest way is:

```bash
cp .env.example .env
```

Then edit `.env`.

If you want live multi-LLM comparison, set these environment variables before starting:

```bash
export OPENAI_API_KEY=your_key
export OPENAI_MODEL=your_openai_model
export XAI_API_KEY=your_key
export XAI_MODEL=your_xai_model
export GEMINI_API_KEY=your_key
export GEMINI_MODEL=your_gemini_model
```

Check status:

```bash
docker compose ps
```

Open:

- Frontend: `http://localhost:3000`
- Backend API: `http://localhost:8080/api`
- Backend health: `http://localhost:8080/api/actuator/health`
- Bias agent health: `http://localhost:8002/health`

## Quick Smoke Test

1. Open `http://localhost:3000`
2. Click `Load Demo Values`
3. Click `Start Workflow`
4. Wait for the workflow status to move to `COMPLETED`
5. Review the generated metrics table

For the LLM comparison flow:

1. Open `http://localhost:3000`
2. Enter a question in `Compare 3 Models`
3. Keep providers as `openai,xai,gemini` or adjust them
4. Click `Compare Responses`
5. Review each provider's response, the bias verdict, and the selected least-biased answer

Demo dataset path:

```text
/data/credit_approval_sample.csv
```

## Local Validation

Python tests:

```bash
cd agents
pytest -q
```

Backend tests:

```bash
cd backend
mvn -Dmaven.repo.local=../.m2 test
```

## Stop The Stack

```bash
docker compose down
```

To also remove the database volume:

```bash
docker compose down -v
```

## Deploy

This project is easiest to deploy as containers.

### Option 1: Single VM

1. Copy the project to a Linux VM with Docker installed.
2. Change secrets before deployment:
   - `ADMIN_PASSWORD`
   - `DB_PASSWORD`
   - `JWT_SECRET`
3. Start the stack:

```bash
docker compose up --build -d
```

4. Put Nginx, Caddy, or a cloud load balancer in front of port `3000`.
5. Restrict direct public access to PostgreSQL and Kafka ports.

This is the easiest hosting method and the one most likely to work quickly.

### Option 2: Build and Push Images

Build images:

```bash
docker build -t your-registry/fairness-backend:latest backend
docker build -t your-registry/fairness-agents:latest agents
docker build -t your-registry/fairness-frontend:latest frontend
```

Push them:

```bash
docker push your-registry/fairness-backend:latest
docker push your-registry/fairness-agents:latest
docker push your-registry/fairness-frontend:latest
```

Then deploy those images with:

- Docker Compose on a server
- Kubernetes
- ECS / Azure Container Apps / Cloud Run, if you externalize PostgreSQL and Kafka

## Production Notes

- Replace demo secrets before exposing the app publicly.
- Use a managed PostgreSQL and Kafka service for anything beyond local demos.
- Mount sample data only if you want the built-in demo dataset in production.
- Keep only the frontend publicly exposed; place backend and agents on a private network.
- The multi-LLM feature depends on provider API keys and model names being set in the backend environment.
- The bias verdict is heuristic and intended as a practical screening layer, not a final ethics or compliance determination.
