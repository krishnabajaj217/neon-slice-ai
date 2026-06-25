import cv2
import mediapipe as mp
from mediapipe.tasks import python
from mediapipe.tasks.python import vision
import numpy as np
import socket, json, time, struct
from collections import deque

# ── TCP ──────────────────────────────────────────────────────────
sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
print("Connecting to JavaFX…")
while True:
    try:
        sock.connect(("127.0.0.1", 5005))
        break
    except ConnectionRefusedError:
        time.sleep(0.5)
print("Connected!")

# ── MediaPipe ─────────────────────────────────────────────────────
det = vision.HandLandmarker.create_from_options(
    vision.HandLandmarkerOptions(
        base_options=python.BaseOptions(model_asset_path='hand_landmarker.task'),
        num_hands=1))

CONNECTIONS = [
    (0,1),(1,2),(2,3),(3,4),(0,5),(5,6),(6,7),(7,8),
    (5,9),(9,10),(10,11),(11,12),(9,13),(13,14),(14,15),(15,16),
    (13,17),(0,17),(17,18),(18,19),(19,20)
]

cap = cv2.VideoCapture(0)

# ── Slash logic ───────────────────────────────────────────────────
# Track CENTER OF PALM (landmark 9)
# Slash = hand moved >= SLASH_PX across last N frames
HISTORY  = deque(maxlen=6)
SLASH_PX = 30   # Very low threshold for extremely smooth and easy cutting

trail = deque(maxlen=20)

def send(payload, frame):
    ok, enc = cv2.imencode('.jpg', frame, [int(cv2.IMWRITE_JPEG_QUALITY), 72])
    if not ok:
        return
    jb  = json.dumps(payload).encode()
    ib  = enc.tobytes()
    pkt = struct.pack(">I", len(jb)) + jb + struct.pack(">I", len(ib)) + ib
    sock.sendall(pkt)

def detect_gesture(lms):
    w = lms[0]
    def is_extended(tip, pip):
        t = lms[tip]
        p = lms[pip]
        dist_tip = np.hypot(t.x - w.x, t.y - w.y)
        dist_pip = np.hypot(p.x - w.x, p.y - w.y)
        return dist_tip > dist_pip * 1.15

    i = is_extended(8, 6)
    m = is_extended(12, 10)
    r = is_extended(16, 14)
    p = is_extended(20, 18)

    ext_count = sum([i, m, r, p])

    if ext_count >= 3:                  return "PALM"
    if ext_count == 2 and i and m:      return "TWO_FINGERS"
    if ext_count == 1 and i:            return "INDEX"
    if ext_count == 0:                  return "FIST"
    return "IDLE"

def glow_line(img, p1, p2, col_bgr, thick):
    r, g, b = col_bgr
    cv2.line(img, p1, p2, (int(b*0.2), int(g*0.2), int(r*0.2)), thick+8)
    cv2.line(img, p1, p2, (int(b*0.6), int(g*0.6), int(r*0.6)), thick+3)
    cv2.line(img, p1, p2, (b, g, r), thick)

print("Streaming…")
while cap.isOpened():
    ok, frame = cap.read()
    if not ok:
        break
    frame = cv2.flip(frame, 1)
    H, W  = frame.shape[:2]

    # subtle dark overlay
    ov = frame.copy()
    cv2.rectangle(ov, (0,0),(W,H),(8,4,16),-1)
    cv2.addWeighted(ov, 0.3, frame, 0.7, 0, frame)

    mp_img = mp.Image(image_format=mp.ImageFormat.SRGB,
                      data=cv2.cvtColor(frame, cv2.COLOR_BGR2RGB))
    result = det.detect(mp_img)

    fx, fy      = -1, -1
    gesture     = "IDLE"
    is_slashing = False

    if result.hand_landmarks:
        lms     = result.hand_landmarks[0]
        gesture = detect_gesture(lms)

        # ── CENTER OF PALM = landmark 9 ──────────────────────
        ix = int(lms[9].x * W)
        iy = int(lms[9].y * H)
        fx, fy = ix, iy

        HISTORY.append((ix, iy))
        trail.append((ix, iy))

        # Compute total path distance in rolling window
        if len(HISTORY) >= 3:
            dist = sum(
                np.hypot(HISTORY[k][0]-HISTORY[k-1][0],
                         HISTORY[k][1]-HISTORY[k-1][1])
                for k in range(1, len(HISTORY))
            )
            # ONLY register a slash if they have an open PALM
            if dist >= SLASH_PX and gesture == "PALM":
                is_slashing = True
                gesture     = "SLASH"

        # Draw skeleton
        for (a, b) in CONNECTIONS:
            p1 = (int(lms[a].x*W), int(lms[a].y*H))
            p2 = (int(lms[b].x*W), int(lms[b].y*H))
            glow_line(frame, p1, p2, (0,255,0), 2)

        # Dots on all landmarks
        for lm in lms:
            cx, cy = int(lm.x*W), int(lm.y*H)
            cv2.circle(frame, (cx,cy), 4, (255,255,255), -1)
            cv2.circle(frame, (cx,cy), 7, (0,255,0), 1)

        # Big cyan highlight on PALM CENTER
        col = (0,255,0) if is_slashing else (0,255,255)
        cv2.circle(frame, (ix,iy), 16, col, -1)
        cv2.circle(frame, (ix,iy), 20, (255,255,255), 2)

    else:
        HISTORY.clear()
        trail.clear()

    # Draw neon trail on webcam feed
    pts = list(trail)
    for i in range(1, len(pts)):
        a  = i / max(len(pts), 1)
        th = max(1, int(a * 10))
        br = int(a * 255)
        glow_line(frame, pts[i-1], pts[i], (0, br, int(br*0.5)), th)

    # HUD
    col = (0,255,0) if is_slashing else (180,180,180)
    cv2.putText(frame, f"Gesture : {gesture}",
                (10,32), cv2.FONT_HERSHEY_SIMPLEX, 0.68, col, 2)
    cv2.putText(frame, f"SLASH   : {'YES' if is_slashing else 'no'}",
                (10,62), cv2.FONT_HERSHEY_SIMPLEX, 0.68, col, 2)

    payload = {
        "x":           fx / W if fx >= 0 else -1.0,
        "y":           fy / H if fy >= 0 else -1.0,
        "is_slashing": is_slashing,
        "gesture":     gesture
    }
    try:
        send(payload, frame)
    except Exception as e:
        print(f"Socket error: {e}")
        break

cap.release()
sock.close()
