import os
import sys
import math
import subprocess
import time
from PIL import Image, ImageDraw, ImageFont

FFMPEG_PATH = r"C:\Users\Redwan Ahmmed\AppData\Local\Microsoft\WinGet\Packages\Gyan.FFmpeg.Essentials_Microsoft.Winget.Source_8wekyb3d8bbwe\ffmpeg-9.0.1-essentials_build\bin\ffmpeg.exe"
OUTPUT_DIR = r"e:\lil_bean_keychain\dist"
OUTPUT_MP4 = os.path.join(OUTPUT_DIR, "LilBean_Full_App_Tour.mp4")
BRAIN_DIR = r"C:\Users\Redwan Ahmmed\.gemini\antigravity\brain\ccc3ba88-4213-426a-895e-5d7d04f98592"
BRAIN_MP4 = os.path.join(BRAIN_DIR, "LilBean_Full_App_Tour.mp4")

WIDTH = 1920
HEIGHT = 1080
FPS = 30
DURATION_SEC = 35
TOTAL_FRAMES = FPS * DURATION_SEC

# Colors (Pookie Pastel Palette)
BG_TOP = (255, 248, 240)
BG_BOTTOM = (252, 236, 231)
COCOA = (56, 39, 31)
COCOA_LIGHT = (106, 81, 68)
CREAM_BG = (255, 247, 237)
CREAM_CARD = (255, 253, 249)
MATCHA_PUFF = (188, 214, 176)
MATCHA_DARK = (122, 153, 110)
BABY_ROSE = (255, 202, 212)
PEACH_BLUSH = (246, 179, 151)
STRAWBERRY = (253, 226, 228)
FAIRY_LILAC = (232, 223, 245)
HONEY = (252, 246, 189)
OLED_BG = (4, 8, 16)
OLED_BLUE = (56, 189, 248)
OLED_BLUE_DIM = (20, 90, 130)

# Try to load Windows system fonts
def get_font(size, bold=False):
    font_names = [
        "seguisb.ttf" if bold else "segoeui.ttf",
        "arialbd.ttf" if bold else "arial.ttf",
        "consola.ttf"
    ]
    for fn in font_names:
        try:
            return ImageFont.truetype(fn, size)
        except Exception:
            continue
    return ImageFont.load_default()

font_title = get_font(26, bold=True)
font_subtitle = get_font(18, bold=True)
font_caption = get_font(20, bold=False)
font_body = get_font(16, bold=False)
font_badge = get_font(13, bold=True)
font_phone_title = get_font(22, bold=True)
font_phone_sub = get_font(13, bold=False)
font_oled_large = get_font(26, bold=True)
font_oled_med = get_font(20, bold=True)
font_oled_small = get_font(14, bold=True)
font_oled_face = get_font(36, bold=True)

# Pre-generate gradient background
print("Generating background canvas...")
bg_img = Image.new("RGB", (WIDTH, HEIGHT), BG_TOP)
draw_bg = ImageDraw.Draw(bg_img)
for y in range(HEIGHT):
    factor = y / HEIGHT
    r = int(BG_TOP[0] * (1 - factor) + BG_BOTTOM[0] * factor)
    g = int(BG_TOP[1] * (1 - factor) + BG_BOTTOM[1] * factor)
    b = int(BG_TOP[2] * (1 - factor) + BG_BOTTOM[2] * factor)
    draw_bg.line([(0, y), (WIDTH, y)], fill=(r, g, b))

# Add cute decorative sparkles
sparkles = [(150, 80), (1800, 90), (670, 160), (1250, 170), (700, 820), (1240, 830), (100, 980), (1820, 970)]
for sx, sy in sparkles:
    draw_bg.text((sx, sy), "✦", fill=PEACH_BLUSH, font=font_title)
    draw_bg.text((sx + 30, sy - 10), "♥", fill=BABY_ROSE, font=font_subtitle)

# Scene Schedule
scenes = [
    {"start": 0, "end": 5, "num": "01", "name": "COLD BOOT & EARLY SPLASH", "cap": "Scene 1: Instant offline cold boot in 2.6s. Plays 'Pretty girl / Sumu' animation without Wi-Fi."},
    {"start": 5, "end": 10, "num": "02", "name": "1-TAP BLUETOOTH PAIRING", "cap": "Scene 2: Option A Zero-App Setup: Sumu opens iPhone Settings -> Bluetooth and taps 'Lil Bean' for 1-tap bonding."},
    {"start": 10, "end": 18, "num": "03", "name": "POOKIE MOOD & EXPRESSION SYNC", "cap": "Scene 3: Live Expression Engine: Tapping any mood updates OLED and phone in <50ms with drifting love particles."},
    {"start": 18, "end": 24, "num": "04", "name": "APPLE IBEACON PROXIMITY RADAR", "cap": "Scene 4: Interleaved Apple iBeacon: iOS CoreLocation provides sub-meter proximity radar ranging down to 0.3m."},
    {"start": 24, "end": 29, "num": "05", "name": "OPTION A: SEPARATION LOST SCREEN", "cap": "Scene 5: Option A Separation: Walking away >20s automatically triggers Emergency Finder screen with her phone number."},
    {"start": 29, "end": 33, "num": "06", "name": "OPTION B: TRIPLE-TAP BACKUP GESTURE", "cap": "Scene 6: Option B Backup: Rapid triple-tap on the hardware touch sensor toggles the Lost screen anytime offline."},
    {"start": 33, "end": 35, "num": "07", "name": "DUAL-SLOT BLE OTA UPDATE", "cap": "Scene 7: Dual-slot OTA update: Streams signed ECDSA P-256 .lbo bundle wirelessly with touch confirmation."}
]

def get_scene(t):
    for s in scenes:
        if s["start"] <= t < s["end"]:
            return s
    return scenes[-1]

def render_frame(frame_idx):
    t = frame_idx / FPS
    current_scene = get_scene(t)
    
    img = bg_img.copy()
    draw = ImageDraw.Draw(img, "RGBA")
    
    # 1. TOP HEADER BAR
    # Header card
    draw.rounded_rectangle([60, 20, WIDTH - 60, 85], radius=20, fill=(255, 255, 255, 230), outline=(242, 227, 213, 255), width=2)
    # Title badge
    draw.rounded_rectangle([75, 32, 380, 72], radius=12, fill=STRAWBERRY)
    draw.text((90, 42), "♥ LIL BEAN POOKIE TOUR ♥", fill=COCOA, font=font_badge)
    # Chapter indicator
    chap_txt = f"[{current_scene['num']}/07] {current_scene['name']}"
    draw.text((400, 40), chap_txt, fill=COCOA, font=font_subtitle)
    # Timecode
    mins = int(t // 60)
    secs = int(t % 60)
    draw.text((WIDTH - 200, 42), f"{mins:02d}:{secs:02d} / 00:35", fill=COCOA_LIGHT, font=font_body)
    
    # Progress Scrubber Line
    pct = t / DURATION_SEC
    draw.rounded_rectangle([60, 92, WIDTH - 60, 98], radius=3, fill=(230, 215, 205, 200))
    draw.rounded_rectangle([60, 92, 60 + int((WIDTH - 120) * pct), 98], radius=3, fill=PEACH_BLUSH)
    
    # -------------------------------------------------------------
    # 2. LEFT PANEL: iPHONE 11 (iOS SwiftUI App)
    # -------------------------------------------------------------
    ix1, iy1, ix2, iy2 = 90, 115, 590, 960
    # Phone outer frame
    draw.rounded_rectangle([ix1, iy1, ix2, iy2], radius=50, fill=(30, 41, 59), outline=(15, 23, 42), width=6)
    # Screen inner
    sx1, sy1, sx2, sy2 = ix1 + 14, iy1 + 14, ix2 - 14, iy2 - 14
    draw.rounded_rectangle([sx1, sy1, sx2, sy2], radius=40, fill=CREAM_BG)
    
    # iPhone Notch
    draw.rounded_rectangle([sx1 + 120, sy1, sx2 - 120, sy1 + 24], radius=12, fill=(30, 41, 59))
    draw.ellipse([sx1 + 220, sy1 + 8, sx1 + 228, sy1 + 16], fill=(51, 65, 85)) # camera
    
    # iOS Status Bar
    draw.text((sx1 + 30, sy1 + 10), "9:41", fill=COCOA, font=font_badge)
    draw.text((sx2 - 75, sy1 + 10), "5G  100%", fill=COCOA, font=font_badge)
    
    # iOS App Top Bar
    draw.text((sx1 + 25, sy1 + 45), "Lil Bean", fill=COCOA, font=font_phone_title)
    draw.text((sx1 + 25, sy1 + 75), "For Sumu with Love ♥", fill=COCOA_LIGHT, font=font_phone_sub)
    
    # Connection Pill
    conn_text = "● Connected" if t >= 5 and not (24 <= t < 29) else ("Separated" if 24 <= t < 29 else "Searching...")
    conn_color = MATCHA_PUFF if t >= 5 and not (24 <= t < 29) else (BABY_ROSE if 24 <= t < 29 else STRAWBERRY)
    draw.rounded_rectangle([sx2 - 140, sy1 + 48, sx2 - 25, sy1 + 78], radius=15, fill=conn_color)
    draw.text((sx2 - 130, sy1 + 55), conn_text, fill=COCOA, font=font_badge)
    
    # Pookie Mascot Card (Center of iOS screen)
    cx, cy = (sx1 + sx2) // 2, sy1 + 250
    # Card background
    draw.rounded_rectangle([sx1 + 25, sy1 + 105, sx2 - 25, sy1 + 430], radius=30, fill=CREAM_CARD, outline=(242, 227, 213), width=2)
    
    # Bean Body (Matcha Squircle with breathing bounce)
    bounce = math.sin(t * 4.0) * 5 if t >= 5 else 0
    bx1, by1, bx2, by2 = cx - 80, cy - 80 + bounce, cx + 80, cy + 80 + bounce
    draw.rounded_rectangle([bx1, by1, bx2, by2], radius=45, fill=MATCHA_PUFF, outline=COCOA, width=4)
    
    # Blush Cheeks
    draw.ellipse([cx - 65, cy + 15 + bounce, cx - 35, cy + 35 + bounce], fill=BABY_ROSE)
    draw.ellipse([cx + 35, cy + 15 + bounce, cx + 65, cy + 35 + bounce], fill=BABY_ROSE)
    
    # Eyes & Mouth based on scene mood
    blink = (int(t * 2) % 6 == 0) and (int(t * 10) % 5 == 0)
    if t < 5:
        # Sleeping/waking
        draw.text((cx - 45, cy - 25 + bounce), "●", fill=COCOA, font=font_title)
        draw.text((cx + 25, cy - 25 + bounce), "●", fill=COCOA, font=font_title)
        draw.text((cx - 8, cy + 5 + bounce), "‿", fill=COCOA, font=font_title)
    elif 10 <= t < 14:
        # Happy: ^ ◡ ^
        draw.text((cx - 45, cy - 30 + bounce), "^", fill=COCOA, font=font_oled_large)
        draw.text((cx + 25, cy - 30 + bounce), "^", fill=COCOA, font=font_oled_large)
        draw.text((cx - 10, cy + 5 + bounce), "◡", fill=COCOA, font=font_title)
    elif 14 <= t < 18:
        # Love: ♥ ‿ ♥ with floating hearts
        draw.text((cx - 48, cy - 25 + bounce), "♥", fill=BABY_ROSE, font=font_oled_large)
        draw.text((cx + 22, cy - 25 + bounce), "♥", fill=BABY_ROSE, font=font_oled_large)
        draw.text((cx - 8, cy + 5 + bounce), "‿", fill=COCOA, font=font_title)
        # floating heart
        h_offset = (t * 60) % 100
        draw.text((cx + 60, cy - 50 - h_offset), "♥", fill=BABY_ROSE, font=font_title)
        draw.text((cx - 80, cy - 30 - h_offset * 0.8), "♥", fill=PEACH_BLUSH, font=font_subtitle)
    else:
        # Normal
        if blink:
            draw.line([(cx - 45, cy - 10 + bounce), (cx - 20, cy - 10 + bounce)], fill=COCOA, width=4)
            draw.line([(cx + 20, cy - 10 + bounce), (cx + 45, cy - 10 + bounce)], fill=COCOA, width=4)
        else:
            draw.text((cx - 45, cy - 25 + bounce), "●", fill=COCOA, font=font_title)
            draw.text((cx + 25, cy - 25 + bounce), "●", fill=COCOA, font=font_title)
        draw.text((cx - 8, cy + 5 + bounce), "‿", fill=COCOA, font=font_title)
        
    mood_name = "Happy Pookie 😊" if 10 <= t < 14 else ("In Love Pookie 🥰" if 14 <= t < 18 else "Normal Bean ✿")
    draw.text((cx - 60, sy1 + 360), mood_name, fill=COCOA, font=font_subtitle)
    draw.text((cx - 65, sy1 + 390), "⚡ 94% Juice • 4120 mV", fill=COCOA_LIGHT, font=font_badge)
    
    # iOS iBeacon Radar Card (Y: sy1 + 445..sy1 + 610)
    draw.rounded_rectangle([sx1 + 25, sy1 + 445, sx2 - 25, sy1 + 610], radius=25, fill=CREAM_CARD, outline=(242, 227, 213), width=2)
    draw.text((sx1 + 45, sy1 + 460), "📡 Apple iBeacon Proximity", fill=COCOA, font=font_subtitle)
    
    # Pulsing Radar animation
    rx, ry = sx1 + 100, sy1 + 540
    radar_pulse = int((t * 40) % 40)
    draw.ellipse([rx - radar_pulse, ry - radar_pulse, rx + radar_pulse, ry + radar_pulse], outline=MATCHA_PUFF, width=3)
    draw.ellipse([rx - 15, ry - 15, rx + 15, ry + 15], fill=MATCHA_DARK)
    
    dist_txt = "Immediate (< 0.5m)" if t < 22 else ("Near (1.4m)" if t < 24 else "Far / Out of Range")
    draw.text((rx + 50, ry - 20), dist_txt, fill=COCOA, font=font_subtitle)
    draw.text((rx + 50, ry + 5), "CoreLocation Kernel Tracking", fill=COCOA_LIGHT, font=font_phone_sub)
    
    # Action buttons
    draw.rounded_rectangle([sx1 + 25, sy1 + 630, sx1 + 225, sy1 + 695], radius=20, fill=COCOA)
    draw.text((sx1 + 60, sy1 + 652), "Ping Bean 🔔", fill=(255, 255, 255), font=font_subtitle)
    
    draw.rounded_rectangle([sx1 + 245, sy1 + 630, sx2 - 25, sy1 + 695], radius=20, fill=STRAWBERRY)
    draw.text((sx1 + 280, sy1 + 652), "Snooze 💤", fill=COCOA, font=font_subtitle)
    
    # Native iOS Bluetooth Pairing Request Modal (Scene 2: 5 <= t < 10)
    if 5 <= t < 10:
        draw.rounded_rectangle([sx1 + 20, sy1 + 200, sx2 - 20, sy1 + 460], radius=25, fill=(255, 255, 255, 250), outline=(200, 200, 200), width=2)
        draw.text((sx1 + 80, sy1 + 230), "Bluetooth Pairing Request", fill=(15, 23, 42), font=font_subtitle)
        draw.text((sx1 + 50, sy1 + 270), "'Lil Bean' would like to pair with", fill=(71, 85, 105), font=font_body)
        draw.text((sx1 + 130, sy1 + 295), "your iPhone 11.", fill=(71, 85, 105), font=font_body)
        # Buttons
        draw.line([(sx1 + 20, sy1 + 370), (sx2 - 20, sy1 + 370)], fill=(226, 232, 240), width=2)
        draw.line([(cx, sy1 + 370), (cx, sy1 + 460)], fill=(226, 232, 240), width=2)
        draw.text((sx1 + 80, sy1 + 400), "Cancel", fill=(100, 116, 139), font=font_subtitle)
        draw.text((cx + 70, sy1 + 400), "Pair", fill=(14, 165, 233), font=font_subtitle)
        
    # iOS Notification Banner (Scene 5: 24 <= t < 29)
    if 24 <= t < 29:
        draw.rounded_rectangle([sx1 + 15, sy1 + 40, sx2 - 15, sy1 + 125], radius=20, fill=(255, 255, 255, 250), outline=BABY_ROSE, width=2)
        draw.rounded_rectangle([sx1 + 28, sy1 + 52, sx1 + 72, sy1 + 96], radius=10, fill=PEACH_BLUSH)
        draw.text((sx1 + 38, sy1 + 62), "LB", fill=(255, 255, 255), font=font_subtitle)
        draw.text((sx1 + 85, sy1 + 53), "Lil Bean Alert", fill=(15, 23, 42), font=font_subtitle)
        draw.text((sx1 + 85, sy1 + 76), "Separated! Don't leave your bean behind.", fill=COCOA_LIGHT, font=font_badge)
    
    # -------------------------------------------------------------
    # 3. CENTER PANEL: PHYSICAL ESP32-C3 KEYCHAIN HARDWARE
    # -------------------------------------------------------------
    kx1, ky1, kx2, ky2 = 680, 210, 1240, 890
    # Keychain metallic ring
    draw.ellipse([920, 140, 1000, 220], outline=(203, 213, 225), width=10)
    draw.ellipse([945, 165, 975, 195], outline=(148, 163, 184), width=4)
    
    # Keychain Body (Pookie Squircle in Honey Butter)
    draw.rounded_rectangle([kx1, ky1, kx2, ky2], radius=60, fill=(255, 249, 235), outline=(245, 215, 160), width=6)
    
    # Header label on hardware
    draw.text((kx1 + 40, ky1 + 25), "LIL BEAN KEYCHAIN", fill=(180, 120, 50), font=font_subtitle)
    draw.rounded_rectangle([kx2 - 160, ky1 + 22, kx2 - 40, ky1 + 52], radius=8, fill=(245, 220, 170))
    draw.text((kx2 - 148, ky1 + 28), "ESP32-C3", fill=(140, 80, 20), font=font_badge)
    
    # 128x64 OLED Display Screen Box
    ox1, oy1, ox2, oy2 = kx1 + 40, ky1 + 65, kx2 - 40, ky1 + 385
    draw.rounded_rectangle([ox1, oy1, ox2, oy2], radius=24, fill=OLED_BG, outline=(30, 41, 59), width=5)
    
    # Scanline texture on OLED
    for sly in range(oy1 + 6, oy2 - 6, 6):
        draw.line([(ox1 + 8, sly), (ox2 - 8, sly)], fill=(10, 20, 35))
        
    ocx, ocy = (ox1 + ox2) // 2, (oy1 + oy2) // 2
    
    # Render OLED Content based on Scene
    if t < 5:
        # Scene 1: Boot animation ("Pretty girl / Sumu")
        draw.text((ocx - 100, ocy - 45), "Pretty girl", fill=OLED_BLUE, font=font_oled_large)
        draw.text((ocx - 70, ocy + 5), "♥ Sumu ♥", fill=(186, 230, 253), font=font_oled_med)
    elif 5 <= t < 10:
        # Scene 2: Pairing mode
        draw.text((ocx - 90, ocy - 50), "PAIR PASSKEY", fill=OLED_BLUE, font=font_oled_small)
        draw.text((ocx - 85, ocy - 10), "4 8 1 9 2 0", fill=(255, 255, 255), font=font_oled_large)
        draw.text((ocx - 80, ocy + 40), "Enter on iPhone", fill=OLED_BLUE_DIM, font=font_oled_small)
    elif 10 <= t < 14:
        # Scene 3 Happy Face
        draw.text((ocx - 80, ocy - 50), "^    ^", fill=OLED_BLUE, font=font_oled_face)
        draw.text((ocx - 15, ocy - 5), "◡", fill=OLED_BLUE, font=font_oled_large)
        draw.text((ocx - 90, ocy + 10), "✿", fill=OLED_BLUE_DIM, font=font_oled_small)
        draw.text((ocx + 70, ocy + 10), "✿", fill=OLED_BLUE_DIM, font=font_oled_small)
        draw.text((ocx - 55, ocy + 40), "Happy Bean", fill=OLED_BLUE_DIM, font=font_oled_small)
    elif 14 <= t < 18:
        # Scene 3 Love Face
        draw.text((ocx - 80, ocy - 50), "♥    ♥", fill=OLED_BLUE, font=font_oled_face)
        draw.text((ocx - 15, ocy - 10), "‿", fill=OLED_BLUE, font=font_oled_large)
        draw.text((ocx - 50, ocy + 40), "Love Bean", fill=OLED_BLUE_DIM, font=font_oled_small)
    elif 24 <= t < 33:
        # Scene 5 & 6: Lost Emergency Finder Screen
        draw.text((ocx - 75, ocy - 65), "Lost Lil Bean", fill=OLED_BLUE, font=font_oled_med)
        draw.rounded_rectangle([ocx - 120, ocy - 15, ocx + 120, ocy + 35], radius=10, fill=(8, 47, 73), outline=OLED_BLUE, width=2)
        draw.text((ocx - 90, ocy - 8), "01849630774", fill=(255, 255, 255), font=font_oled_large)
        draw.text((ocx - 65, ocy + 45), "Call me ASAP", fill=OLED_BLUE, font=font_oled_small)
    elif t >= 33:
        # Scene 7: OTA Updating
        draw.text((ocx - 80, ocy - 55), "OTA Update v1.0.1", fill=OLED_BLUE, font=font_oled_small)
        ota_pct = min(100, int(40 + (t - 33) * 30))
        draw.rounded_rectangle([ocx - 110, ocy - 10, ocx + 110, ocy + 15], radius=6, fill=(8, 47, 73), outline=OLED_BLUE, width=2)
        draw.rounded_rectangle([ocx - 108, ocy - 8, ocx - 108 + int(216 * (ota_pct / 100)), ocy + 13], radius=4, fill=OLED_BLUE)
        draw.text((ocx - 60, ocy + 35), f"Writing {ota_pct}%...", fill=(255, 255, 255), font=font_oled_small)
    else:
        # Default normal face
        draw.text((ocx - 70, ocy - 50), "●    ●", fill=OLED_BLUE, font=font_oled_face)
        draw.text((ocx - 15, ocy - 10), "‿", fill=OLED_BLUE, font=font_oled_large)
        draw.text((ocx - 55, ocy + 40), "Normal Bean", fill=OLED_BLUE_DIM, font=font_oled_small)
        
    # Touch Sensor Visual Indicator on Hardware
    touch_active = (29 <= t < 33) # Option B Triple tap active
    tx, ty = ocx, ky1 + 450
    draw.ellipse([tx - 45, ty - 45, tx + 45, ty + 45], fill=(255, 235, 190), outline=(230, 190, 130), width=3)
    if touch_active:
        pulse_r = int((t * 50) % 35) + 45
        draw.ellipse([tx - pulse_r, ty - pulse_r, tx + pulse_r, ty + pulse_r], outline=MATCHA_DARK, width=3)
        draw.ellipse([tx - 25, ty - 25, tx + 25, ty + 25], fill=MATCHA_PUFF)
        draw.text((tx - 40, ty - 10), "TRIPLE", fill=COCOA, font=font_badge)
        draw.text((tx - 25, ty + 5), "TAP!", fill=COCOA, font=font_badge)
    else:
        draw.ellipse([tx - 25, ty - 25, tx + 25, ty + 25], fill=(245, 215, 160))
        draw.text((tx - 18, ty - 8), "Touch", fill=(140, 90, 30), font=font_badge)
        
    draw.text((tx - 65, ty + 60), "TTP223 Sensor (GPIO7)", fill=(160, 110, 50), font=font_phone_sub)
    
    # -------------------------------------------------------------
    # 4. RIGHT PANEL: ANDROID PHONE (Material 3 App)
    # -------------------------------------------------------------
    ax1, ay1, ax2, ay2 = 1330, 115, 1830, 960
    # Phone frame
    draw.rounded_rectangle([ax1, ay1, ax2, ay2], radius=45, fill=(30, 41, 59), outline=(15, 23, 42), width=6)
    asx1, asy1, asx2, asy2 = ax1 + 14, ay1 + 14, ax2 - 14, ay2 - 14
    draw.rounded_rectangle([asx1, asy1, asx2, asy2], radius=35, fill=(250, 248, 245))
    
    # Android Punch Hole
    acx = (asx1 + asx2) // 2
    draw.ellipse([acx - 8, asy1 + 12, acx + 8, asy1 + 28], fill=(15, 23, 42))
    
    # Android Status Bar
    draw.text((asx1 + 25, asy1 + 12), "09:41", fill=COCOA, font=font_badge)
    draw.text((asx2 - 80, asy1 + 12), "LTE  94%", fill=COCOA, font=font_badge)
    
    # Android Top Bar
    draw.text((asx1 + 25, asy1 + 45), "Lil Bean", fill=COCOA, font=font_phone_title)
    draw.rounded_rectangle([asx2 - 110, asy1 + 48, asx2 - 25, asy1 + 78], radius=8, fill=MATCHA_PUFF)
    draw.text((asx2 - 95, asy1 + 55), "Bonded", fill=COCOA, font=font_badge)
    
    # Expression Switcher Grid Card
    draw.rounded_rectangle([asx1 + 20, asy1 + 105, asx2 - 20, asy1 + 340], radius=24, fill=(255, 255, 255), outline=(235, 225, 215), width=2)
    draw.text((asx1 + 35, asy1 + 120), "EXPRESSION MATRIX (9 MOODS)", fill=COCOA_LIGHT, font=font_badge)
    
    # Grid of expressions
    grid_moods = ["Normal", "Happy", "Love", "Sleepy", "Excited", "Surprised"]
    for idx, gm in enumerate(grid_moods):
        row = idx // 3
        col = idx % 3
        gx = asx1 + 35 + col * 135
        gy = asy1 + 155 + row * 80
        is_active = (gm == "Happy" and 10 <= t < 14) or (gm == "Love" and 14 <= t < 18) or (gm == "Normal" and not (10 <= t < 18))
        btn_bg = MATCHA_PUFF if is_active else (245, 243, 240)
        btn_outline = MATCHA_DARK if is_active else (225, 220, 215)
        draw.rounded_rectangle([gx, gy, gx + 125, gy + 65], radius=15, fill=btn_bg, outline=btn_outline, width=2)
        draw.text((gx + 20, gy + 22), gm, fill=COCOA, font=font_subtitle)
        
    # Separation Card
    draw.rounded_rectangle([asx1 + 20, asy1 + 360, asx2 - 20, asy1 + 490], radius=24, fill=(255, 255, 255), outline=(235, 225, 215), width=2)
    draw.text((asx1 + 35, asy1 + 375), "Separation Safeguard", fill=COCOA, font=font_subtitle)
    draw.text((asx1 + 35, asy1 + 405), "Triggers Lost screen after 20s", fill=COCOA_LIGHT, font=font_phone_sub)
    draw.rounded_rectangle([asx1 + 35, asy1 + 435, asx2 - 35, asy1 + 475], radius=10, fill=(245, 240, 235))
    draw.text((asx1 + 45, asy1 + 445), "Contact:  01849630774", fill=COCOA, font=font_subtitle)
    
    # OTA Card
    draw.rounded_rectangle([asx1 + 20, asy1 + 510, asx2 - 20, asy1 + 650], radius=24, fill=(240, 249, 255), outline=(186, 230, 253), width=2)
    draw.text((asx1 + 35, asy1 + 525), "OTA Update Ready (v1.0.1)", fill=(12, 74, 110), font=font_subtitle)
    draw.text((asx1 + 35, asy1 + 555), "Signed ECDSA LBO bundle", fill=(3, 105, 161), font=font_phone_sub)
    if t >= 33:
        ota_pct = min(100, int(40 + (t - 33) * 30))
        draw.rounded_rectangle([asx1 + 35, asy1 + 590, asx2 - 35, asy1 + 610], radius=6, fill=(224, 242, 254))
        draw.rounded_rectangle([asx1 + 35, asy1 + 590, asx1 + 35 + int((asx2 - asx1 - 70) * (ota_pct / 100)), asy1 + 610], radius=6, fill=(2, 132, 199))
        draw.text((asx1 + 35, asy1 + 618), f"Progress: {ota_pct}% (Dual-Slot)", fill=(12, 74, 110), font=font_badge)
        
    # -------------------------------------------------------------
    # 5. BOTTOM SUBTITLE / CLOSED CAPTION BAR
    # -------------------------------------------------------------
    draw.rounded_rectangle([60, 990, WIDTH - 60, 1060], radius=20, fill=(255, 255, 255, 240), outline=(242, 227, 213), width=2)
    draw.rounded_rectangle([75, 1002, 195, 1048], radius=12, fill=COCOA)
    draw.text((95, 1015), "NARRATOR", fill=(255, 255, 255), font=font_badge)
    draw.text((215, 1013), current_scene["cap"], fill=COCOA, font=font_caption)
    
    return img

print("Starting FFmpeg video pipe...")
ffmpeg_cmd = [
    FFMPEG_PATH,
    "-y",
    "-f", "rawvideo",
    "-vcodec", "rawvideo",
    "-s", f"{WIDTH}x{HEIGHT}",
    "-pix_fmt", "rgb24",
    "-r", str(FPS),
    "-i", "-",
    "-c:v", "libx264",
    "-preset", "fast",
    "-crf", "22",
    "-pix_fmt", "yuv420p",
    OUTPUT_MP4
]

pipe = subprocess.Popen(ffmpeg_cmd, stdin=subprocess.PIPE)

t0 = time.time()
print(f"Rendering {TOTAL_FRAMES} frames ({DURATION_SEC}s @ {FPS}fps)...")
for f in range(TOTAL_FRAMES):
    frame_img = render_frame(f)
    pipe.stdin.write(frame_img.tobytes())
    if (f + 1) % 150 == 0 or f == TOTAL_FRAMES - 1:
        elapsed = time.time() - t0
        fps_speed = (f + 1) / elapsed
        print(f"  Frame {f+1}/{TOTAL_FRAMES} ({int((f+1)/TOTAL_FRAMES*100)}%) - Speed: {fps_speed:.1f} fps")

pipe.stdin.close()
pipe.wait()

print(f"Finished encoding: {OUTPUT_MP4}")
if os.path.exists(OUTPUT_MP4):
    size_mb = os.path.getsize(OUTPUT_MP4) / (1024 * 1024)
    print(f"Output MP4 size: {size_mb:.2f} MB")
    
    # Copy to brain dir
    import shutil
    shutil.copyfile(OUTPUT_MP4, BRAIN_MP4)
    print(f"Copied to brain artifact: {BRAIN_MP4}")
