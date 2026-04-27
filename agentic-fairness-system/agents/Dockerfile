FROM python:3.11-slim

WORKDIR /app

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY . .

ENV PYTHONPATH=/app
ENV ENABLE_KAFKA_CONSUMER=true

EXPOSE 8000

CMD ["uvicorn", "agent_1_bias_detection.main:app", "--host", "0.0.0.0", "--port", "8002"]
