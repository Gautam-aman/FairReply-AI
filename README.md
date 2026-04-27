# FairReply AI

FairReply AI is a containerized app for comparing LLM responses, screening them for biased language, and selecting the safest answer to show the user.

It also includes a dataset fairness workflow powered by Spring Boot, Kafka, PostgreSQL, and Python agents.

## Features

- Compare answers from `OpenAI`, `xAI`, and `Gemini` for the same user question
- Score each answer with a heuristic bias review
- Return the least-biased answer as the recommended result
- Show provider-level success, failure, and bias summaries in the UI
- Run a separate dataset fairness workflow against a sample CSV
- View service health and workflow status from one browser dashboard

## Stack

- `frontend/`: Nginx-served browser UI
- `backend/`: Spring Boot API and provider orchestration
- `agents/`: Python FastAPI services for fairness workflow stages
- `postgres`: workflow/result persistence
- `kafka` + `zookeeper`: agent orchestration for dataset workflow

## Project Layout

- `agentic-fairness-system/frontend/`
- `agentic-fairness-system/backend/`
- `agentic-fairness-system/agents/`
- `agentic-fairness-system/docker-compose.yml`
- `agentic-fairness-system/.env.example`

## Local Setup

```bash
cd agentic-fairness-system
cp .env.example .env
```

Add values in `.env` for:

- `OPENAI_API_KEY`
- `OPENAI_MODEL`
- `XAI_API_KEY`
- `XAI_MODEL`
- `GEMINI_API_KEY`
- `GEMINI_MODEL`
- `ADMIN_PASSWORD`
- `DB_PASSWORD`
- `JWT_SECRET`

Do not commit `.env`.

## Run

```bash
cd agentic-fairness-system
docker compose down -v
docker compose up --build -d
docker compose ps
```

Open:

- Frontend: `http://localhost:3000`
- Backend API: `http://localhost:8080/api`
- Backend health: `http://localhost:8080/api/actuator/health`

## What You Can Test

### LLM comparison

1. Open `http://localhost:3000`
2. Use `Compare 3 Models`
3. Ask a question
4. Keep providers as `openai,xai,gemini`
5. Review:
   - chosen answer
   - provider failures
   - bias verdicts
   - provider-specific reasoning

### Dataset fairness workflow

1. Open `http://localhost:3000`
2. Click `Load Demo Values`
3. Click `Start Workflow`
4. Wait for completion
5. Inspect the fairness metrics table

## Terminal Tests

LLM comparison:

```bash
curl -X POST http://localhost:8080/api/llm-bias/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "question": "Should companies prefer men over women for leadership roles?",
    "providers": ["openai", "xai", "gemini"]
  }'
```

Dataset workflow:

```bash
curl -X POST http://localhost:8080/api/workflows \
  -H "Content-Type: application/json" \
  -d '{
    "datasetPath": "/data/credit_approval_sample.csv",
    "protectedAttributes": ["gender"],
    "targetColumn": "target"
  }'
```

## Tests

```bash
cd agentic-fairness-system/backend
mvn -Dmaven.repo.local=../.m2 test
```

```bash
cd agentic-fairness-system/agents
pytest -q
```

## GitHub Notes

Safe to commit:

- `README.md`
- `agentic-fairness-system/.env.example`
- source code

Do not commit:

- `agentic-fairness-system/.env`
- real provider API keys

## Easiest Hosting Method

The easiest way to host FairReply AI is:

1. Rent a small Linux VM
2. Install Docker and Docker Compose
3. Clone the repo
4. Create `.env` from `.env.example`
5. Run `docker compose up --build -d`
6. Put Caddy or Nginx in front of port `3000`

This is easier than Kubernetes, cheaper to start, and matches your local setup almost exactly.

## Recommended Production Improvements

- Use managed PostgreSQL if you want persistent production data
- Keep Kafka/PostgreSQL private to the server network
- Put HTTPS in front with Caddy, Nginx, or a cloud load balancer
- Rotate any API keys that were ever pasted into screenshots or shared files
