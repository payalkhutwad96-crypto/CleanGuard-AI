from ultralytics import YOLO

# Load YOLO11 model
model = YOLO("yolo11n.pt")

# Detect objects in image
results = model("test.jpg", show=True, save=True)

print("Detection Completed Successfully!")