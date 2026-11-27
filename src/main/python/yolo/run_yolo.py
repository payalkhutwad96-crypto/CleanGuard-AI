import uvicorn
from main import app

print("=== CLEAN GUARD YOLO SERVER START ===")

config = uvicorn.Config(
    app=app,
    host="127.0.0.1",
    port=8001,
    log_level="debug",
    lifespan="off"
)

server = uvicorn.Server(config)

print("=== BEFORE SERVER.RUN ===")
server.run()
print("=== AFTER SERVER.RUN ===")
