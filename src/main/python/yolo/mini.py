from fastapi import FastAPI
import uvicorn

app = FastAPI()

@app.get("/")
def home():
    return {"ok": True}

print("File Loaded")

if __name__ == "__main__":
    print("Inside Main")

    uvicorn.run(
        "mini:app",
        host="127.0.0.1",
        port=9000,
        reload=False
    )

    print("Finished")