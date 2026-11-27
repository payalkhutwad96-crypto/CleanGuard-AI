# CleanGuard AI — YOLO Detection Service

FastAPI microservice that wraps the YOLO11 model for waste-detection inference.
Runs as a separate process from the Spring Boot application and is called over HTTP.

## Requirements

- Python 3.10 or newer (3.10 / 3.11 recommended)

## Setup

### 1. Create a virtual environment

```bash
python -m venv venv
```

Activate it:

- **Windows**
  ```bash
  venv\Scripts\activate
  ```
- **macOS / Linux**
  ```bash
  source venv/bin/activate
  ```

### 2. Install dependencies

```bash
pip install -r requirements.txt
```

## Run the server

```bash
uvicorn main:app --host 0.0.0.0 --port 8000
```

The service will be available at `http://localhost:8000`.

## Endpoints

### Health check

```
GET http://localhost:8000/health
```

Response:
```json
{
  "status": "ok",
  "model_loaded": true
}
```

### Detection

```
POST http://localhost:8000/detect
```

- Content type: `multipart/form-data`
- Field name: `image`
- Accepted types: JPEG, PNG

#### Example Postman request

- Method: `POST`
- URL: `http://localhost:8000/detect`
- Body → `form-data` → key `image`, type **File** → select a `.jpg` or `.png` file

#### Example response — detections found

```json
{
  "status": "success",
  "detections": [
    {
      "class": "person",
      "confidence": 0.8734,
      "bbox": [120, 55, 300, 410]
    }
  ]
}
```

#### Example response — nothing detected

```json
{
  "status": "success",
  "detections": []
}
```

#### Example response — invalid image (HTTP 400)

```json
{
  "detail": "Uploaded file is not a valid image."
}
```

#### Example response — internal error (HTTP 500)

```json
{
  "status": "error",
  "message": "Detection failed due to an internal error."
}
