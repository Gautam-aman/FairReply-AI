from fastapi import FastAPI

app = FastAPI(title="Monitoring Agent")


@app.get("/health")
async def health():
    return {"status": "healthy", "agent": "monitoring"}
