from fastapi import FastAPI, UploadFile, File, HTTPException
from fastapi.responses import JSONResponse
from ultralytics import YOLO
import numpy as np
import cv2

app = FastAPI(title="CleanGuard AI YOLO Service")

# Load YOLO model
print("Loading YOLO model...")
model = YOLO("runs/detect/runs/cleanguard_8class_fast/weights/best.pt")
print("YOLO model loaded successfully.")


@app.get("/")
def home():
    return {
        "status": "success",
        "message": "CleanGuard AI YOLO Service is running"
    }


@app.get("/health")
def health():
    return {
        "status": "success",
        "message": "YOLO service is healthy"
    }


@app.post("/detect")
async def detect(image: UploadFile = File(...)):

    # Validate uploaded file
    if not image.content_type or not image.content_type.startswith("image/"):
        raise HTTPException(
            status_code=400,
            detail="Please upload a valid image file."
        )

    try:
        # Read uploaded image
        image_bytes = await image.read()

        if not image_bytes:
            raise HTTPException(
                status_code=400,
                detail="Uploaded image is empty."
            )

        # Convert bytes to OpenCV image
        np_array = np.frombuffer(image_bytes, np.uint8)
        img = cv2.imdecode(np_array, cv2.IMREAD_COLOR)

        if img is None:
            raise HTTPException(
                status_code=400,
                detail="Could not read the uploaded image."
            )

        # Run YOLO detection
        results = model(img)

        detections = []

        # Read all detected objects
        for result in results:
            boxes = result.boxes

            if boxes is None:
                continue

            for box in boxes:
                class_id = int(box.cls[0].item())
                confidence = float(box.conf[0].item())
                class_name = model.names[class_id]

                coordinates = box.xyxy[0].tolist()

                detections.append({
                    "class": str(class_name).upper(),
                    "confidence": confidence,
                    "bbox": [
                        round(float(coordinates[0]), 2),
                        round(float(coordinates[1]), 2),
                        round(float(coordinates[2]), 2),
                        round(float(coordinates[3]), 2)
                    ]
                })

        return JSONResponse(
            status_code=200,
            content={
                "status": "success",
                "detections": detections
            }
        )

    except HTTPException:
        raise

    except Exception as e:
        print("YOLO detection error:", str(e))

        return JSONResponse(
            status_code=500,
            content={
                "status": "error",
                "message": "YOLO detection failed"
            }
        )