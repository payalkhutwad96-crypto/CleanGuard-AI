from ultralytics import YOLO
import cv2

# Load YOLO11 model
model = YOLO("yolo11n.pt")

# Open laptop webcam
cap = cv2.VideoCapture(0)

if not cap.isOpened():
    print("❌ Error: Camera could not be opened.")
    exit()

print("✅ Camera Started Successfully!")
print("Press 'q' to Exit")

while True:
    ret, frame = cap.read()

    if not ret:
        print("❌ Failed to capture frame.")
        break

    # Run YOLO detection
    results = model(frame)

    # Draw detection boxes
    annotated_frame = results[0].plot()

    # Show live video
    cv2.imshow("CleanGuard AI - Live Detection", annotated_frame)

    # Press q to exit
    if cv2.waitKey(1) & 0xFF == ord('q'):
        break

cap.release()
cv2.destroyAllWindows()