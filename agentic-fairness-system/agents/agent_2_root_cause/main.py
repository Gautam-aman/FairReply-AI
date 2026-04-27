from fastapi import FastAPI

app = FastAPI(title="Root Cause Analysis Agent")


@app.get("/health")
async def health():
    return {"status": "healthy", "agent": "root_cause_analysis"}
