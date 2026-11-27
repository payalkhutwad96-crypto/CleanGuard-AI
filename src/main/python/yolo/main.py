from fastapi import FastAPI, UploadFile, File, HTTPException
from fastapi.responses import JSONResponse
from ultralytics import YOLO
import numpy as np
import cv2
import os


# ==========================================
# FASTAPI APPLICATION
# ==========================================

app = FastAPI(
    title="CleanGuard AI YOLO Service",
    version="1.0"
)


# ==========================================
# PROJECT FOLDER PATH
# ==========================================

BASE_DIR = os.path.dirname(
    os.path.abspath(__file__)
)


# ==========================================
# TRAINED YOLO MODEL PATH
# ==========================================

MODEL_PATH = os.path.join(
    BASE_DIR,
    "runs",
    "detect",
    "runs",
    "cleanguard_8class_fast",
    "weights",
    "best.pt"
)


# ==========================================
# GLOBAL MODEL
# ==========================================

model = None


# ==========================================
# LOAD YOLO MODEL
# ==========================================

def load_model():

    global model

    # Model already loaded
    if model is not None:
        return model

    # Check whether best.pt exists
    if not os.path.exists(MODEL_PATH):

        raise FileNotFoundError(
            f"Trained model not found: {MODEL_PATH}"
        )

    print()
    print("==========================================")
    print("Loading YOLO model...")
    print("==========================================")
    print(f"Model path: {MODEL_PATH}")

    model = YOLO(MODEL_PATH)

    print("YOLO model loaded successfully.")
    print("==========================================")
    print()

    return model


# ==========================================
# HOME
# ==========================================

@app.get("/")
def home():

    return {
        "status": "success",
        "message": "CleanGuard AI YOLO service is running",
        "service": "YOLOv11",
        "port": 8001
    }


# ==========================================
# HEALTH CHECK
# ==========================================

@app.get("/health")
def health():

    model_ready = os.path.exists(
        MODEL_PATH
    )

    return {
        "status": "success",
        "service": "CleanGuard AI YOLO",
        "modelReady": model_ready,
        "modelPath": MODEL_PATH
    }


# ==========================================
# YOLO DETECTION
# ==========================================

@app.post("/detect")
async def detect(
    image: UploadFile = File(...)
):

    # ======================================
    # VALIDATE FILE TYPE
    # ======================================

    if (
        not image.content_type
        or not image.content_type.startswith("image/")
    ):

        raise HTTPException(
            status_code=400,
            detail="Only image files are allowed"
        )


    try:

        # ==================================
        # READ IMAGE
        # ==================================

        image_bytes = await image.read()

        if not image_bytes:

            raise HTTPException(
                status_code=400,
                detail="Empty image file"
            )


        # ==================================
        # CONVERT BYTES TO NUMPY
        # ==================================

        np_image = np.frombuffer(
            image_bytes,
            np.uint8
        )


        # ==================================
        # DECODE IMAGE USING OPENCV
        # ==================================

        frame = cv2.imdecode(
            np_image,
            cv2.IMREAD_COLOR
        )


        if frame is None:

            raise HTTPException(
                status_code=400,
                detail="Invalid image"
            )


        # ==================================
        # LOAD TRAINED YOLO MODEL
        # ==================================

        yolo_model = load_model()


        # ==================================
        # RUN YOLO DETECTION
        # ==================================

        print()
        print("==========================================")
        print("Running YOLO detection...")
        print(f"Image: {image.filename}")
        print("Confidence: 0.01")
        print("IoU: 0.45")
        print("Image size: 640")
        print("==========================================")


        results = yolo_model(
            frame,
            conf=0.01,
            iou=0.45,
            imgsz=640,
            verbose=False
        )


        # ==================================
        # STORE DETECTIONS
        # ==================================

        detections = []


        # ==================================
        # PROCESS YOLO RESULTS
        # ==================================

        for result in results:

            if result.boxes is None:
                continue


            for box in result.boxes:

                # ------------------------------
                # CLASS ID
                # ------------------------------

                class_id = int(
                    box.cls[0].item()
                )


                # ------------------------------
                # CONFIDENCE
                # ------------------------------

                confidence = float(
                    box.conf[0].item()
                )


                # ------------------------------
                # CLASS NAME
                # ------------------------------

                class_name = result.names[
                    class_id
                ]


                # ------------------------------
                # BOUNDING BOX
                # ------------------------------

                x1, y1, x2, y2 = (
                    box.xyxy[0]
                    .cpu()
                    .tolist()
                )


                # ------------------------------
                # ADD DETECTION
                # ------------------------------

                detections.append({

                    "class": str(
                        class_name
                    ),

                    "confidence": round(
                        confidence,
                        6
                    ),

                    "bbox": [

                        round(
                            x1,
                            2
                        ),

                        round(
                            y1,
                            2
                        ),

                        round(
                            x2,
                            2
                        ),

                        round(
                            y2,
                            2
                        )
                    ]
                })


        # ==================================
        # PRINT DETECTION RESULT
        # ==================================

        print()
        print("==========================================")
        print(
            f"Detections found: {len(detections)}"
        )
        print("==========================================")


        for index, detection in enumerate(
            detections,
            start=1
        ):

            print(
                f"{index}. "
                f"{detection['class']} "
                f"- "
                f"{detection['confidence'] * 100:.2f}%"
            )


        print()


        # ==================================
        # RETURN RESPONSE
        # ==================================

        return JSONResponse(

            status_code=200,

            content={

                "status": "success",

                "filename": image.filename,

                "detections": detections,

                "count": len(
                    detections
                )
            }
        )


    # ======================================
    # MODEL NOT FOUND
    # ======================================

    except FileNotFoundError as e:

        print()
        print("ERROR: YOLO model not found.")
        print(str(e))
        print()

        return JSONResponse(

            status_code=503,

            content={

                "status": "error",

                "message":
                    "Trained YOLO model is not available yet",

                "modelPath":
                    MODEL_PATH
            }
        )


    # ======================================
    # HTTP EXCEPTION
    # ======================================

    except HTTPException:

        raise


    # ======================================
    # OTHER ERRORS
    # ======================================

    except Exception as e:

        print()
        print("==========================================")
        print("YOLO DETECTION ERROR")
        print("==========================================")
        print(str(e))
        print("==========================================")
        print()

        return JSONResponse(

            status_code=500,

            content={

                "status": "error",

                "message":
                    "YOLO detection failed",

                "error":
                    str(e)
            }
        )


# ==========================================
# START SERVER
# ==========================================

if __name__ == "__main__":

    import uvicorn


    print()
    print("==========================================")
    print("   CLEAN GUARD AI YOLO SERVER")
    print("==========================================")
    print()
    print(
        "Server URL: "
        "http://127.0.0.1:8001"
    )
    print(
        "Health URL: "
        "http://127.0.0.1:8001/health"
    )
    print(
        "Detection URL: "
        "http://127.0.0.1:8001/detect"
    )
    print(
        "Swagger URL: "
        "http://127.0.0.1:8001/docs"
    )
    print()
    print(
        f"Model path: {MODEL_PATH}"
    )
    print()
    print("==========================================")
    print()


    uvicorn.run(

        app,

        host="127.0.0.1",

        port=8001
    )
