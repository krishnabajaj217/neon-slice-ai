# Neon Slice AI

A real-time, webcam-based cyberpunk fruit-slicing game powered by Computer Vision. This project demonstrates a high-performance split-screen architecture using Python for machine learning inference and JavaFX for the game engine, communicating via local TCP sockets.

![Neon Slice AI](https://img.shields.io/badge/Status-Active-brightgreen)
![Tech Stack](https://img.shields.io/badge/Tech-Python%20%7C%20JavaFX%20%7C%20OpenCV%20%7C%20MediaPipe-blue)

## 🎥 Demo Video
## 🎥 Demo Video

Watch the 44-second demo here: https://www.linkedin.com/posts/krishna-bajaj-199352381_ai-computervision-python-ugcPost-7475824576653008896-1Kqn/?utm_source=share&utm_medium=member_desktop&rcm=ACoAAF4zl4UB_KrBsc6IlDOjj4XpoPFvIqz8OLs

The demo shows:
- Live webcam hand tracking
- Green MediaPipe hand landmarks
- Open palm to start/resume
- Fist to stop/pause
- Two fingers to activate freeze mode
- Index finger slash to cut fruits
 

## 📁 Project Structure

```text
neon-slice-ai/
│
├── python/
│   ├── vision_engine.py
│   ├── hand_landmarker.task
│   └── requirements.txt
│
├── java/
│   ├── pom.xml
│   ├── run.ps1
│   ├── apache-maven-3.9.6/
│   └── src/main/java/com/neonslice/
│       ├── Main.java
│       ├── GameEngine.java
│       └── SocketServer.java
│
└── README.md
```


## 🎮 Features
- **Computer Vision Control**: Uses your real laptop webcam and MediaPipe to track your hand joints in real-time.
- **Gesture Recognition**: 
  - ✋ **Open Palm**: Start or Resume the game.
  - ✊ **Fist**: Pause the game.
  - ✌️ **Two Fingers**: Activate "Matrix Time Freeze" (slows down fruits for epic combos).
  - ⚡ **Fast Swipe**: Triggers a cyber-blade slash.
- **Dynamic Cyber-Blades**: The color and intensity of your slash trail evolves as your combo multiplier increases.
- **Split-Screen Unified UI**: Streams live, compressed JPEG video frames from Python directly into the JavaFX application over TCP, creating a seamless single-window experience.

## 🏗️ Architecture
1. **Python Vision Engine (`/python`)**: Captures webcam frames, processes hand landmarks via MediaPipe `HandLandmarker`, draws glowing green joints, and compresses the frame to JPEG.
2. **TCP Socket Stream**: Python acts as a client, sending a continuous binary stream of JSON gesture data and JPEG image bytes to the local Java server at 60 FPS.
3. **JavaFX Game Engine (`/java`)**: A multi-threaded Java server receives the stream. The JavaFX UI thread updates the left-side `ImageView` with the webcam feed while running the physics, collision detection, and particle effects for the game on the right-side `Canvas`.

## 🚀 How to Run

### 1. Start the JavaFX Game Server
The Java application must be started first to open the TCP port (5005).
- Open the `java` folder in your preferred IDE (IntelliJ IDEA, VS Code, Eclipse).
- Ensure you have JDK 17+ installed.
- Run `com.neonslice.Main`.
*(The app will launch and say "Hold OPEN PALM to Start", waiting for the Python connection).*

### 2. Start the Python Vision Engine
- Ensure you have Python 3.9+ installed.
- Navigate to the `python` directory.
- Install dependencies:
  ```bash
  pip install -r requirements.txt
  ```
- Run the engine:
  ```bash
  python vision_engine.py
  ```
*(The Python script will automatically download the MediaPipe `.task` model if missing, connect to the Java app, and begin streaming).*

## 💡 Lessons Learned
- **Cross-Language IPC**: Implementing a custom binary protocol over TCP to send both JSON metadata and raw image bytes simultaneously required careful byte-buffer management to prevent desynchronization.
- **Game Loop Optimization**: Rendering complex particle systems and line-segment collision detection in JavaFX requires strict separation of state updates and Canvas drawing calls inside the `AnimationTimer`.
