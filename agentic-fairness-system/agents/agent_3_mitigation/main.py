from fastapi import FastAPI

app = FastAPI(title="Mitigation Agent")


@app.get("/health")
async def health():
    return {"status": "healthy", "agent": "mitigation"}
