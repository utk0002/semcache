
FROM python:3.11-slim

WORKDIR /app

# Copy dependency list
COPY requirements.txt .

# Install CPU-only PyTorch to avoid unnecessary GPU packages
RUN python -m pip install --no-cache-dir \
    --index-url https://download.pytorch.org/whl/cpu torch

# Install remaining Python dependencies
RUN python -m pip install --no-cache-dir -r requirements.txt

# Copy application code
COPY main.py .

# Start the embedding service
CMD ["uvicorn", "main:app", "--host", "0.0.0.0", "--port", "8000"]
