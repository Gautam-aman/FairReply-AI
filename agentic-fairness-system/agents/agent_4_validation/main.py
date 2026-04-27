from fastapi import FastAPI

app = FastAPI(title="Validation Agent")


@app.get("/health")
async def health():
    return {"status": "healthy", "agent": "validation"}
