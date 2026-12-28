import numpy as np, subprocess, os, sys
from scipy.signal import butter, sosfilt
from scipy.io import wavfile

SR = 44100
OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
rng = np.random.default_rng(7)

def t(d): return np.linspace(0, d, int(SR * d), endpoint=False)
def noise(d): return rng.standard_normal(int(SR * d))
def lp(x, f, o=4): return sosfilt(butter(o, f, 'low', fs=SR, output='sos'), x)
def hp(x, f, o=4): return sosfilt(butter(o, f, 'high', fs=SR, output='sos'), x)
def bp(x, lo, hi, o=3): return sosfilt(butter(o, [lo, hi], 'band', fs=SR, output='sos'), x)
def env(x, a, d_tau):
    n = len(x); tt = np.arange(n) / SR
    e = np.minimum(tt / a, 1.0) * np.exp(-np.maximum(tt - a, 0) / d_tau)
    return x * e
def norm(x, peak=0.9):
    x = x - np.mean(x)
    return x / (np.max(np.abs(x)) + 1e-9) * peak
def fade(x, ms=8):
    n = int(SR * ms / 1000); x = x.copy()
    x[:n] *= np.linspace(0, 1, n); x[-n:] *= np.linspace(1, 0, n); return x

def save(name, x):
    x = fade(norm(x))
    wav = os.path.join(OUT, name + '.wav')
    wavfile.write(wav, SR, (x * 32767).astype(np.int16))
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-ac', '1',
                    '-c:a', 'libvorbis', '-q:a', '5', os.path.join(OUT, name + '.ogg')], check=True)
    os.remove(wav)

def thud(d=1.6, f0=70, f1=28, rumble=0.8):
    tt = t(d)
    freq = f1 + (f0 - f1) * np.exp(-tt * 9)
    body = np.sin(2 * np.pi * np.cumsum(freq) / SR)
    body = env(body, 0.002, 0.22)
    n = lp(noise(d), 180) ; n = env(n, 0.003, 0.35) * rumble
    crack = env(bp(noise(d), 600, 3000), 0.001, 0.025) * 0.35
    return body * 1.2 + n + crack

# --- Stomps (3 variants, heavy) ---
for i, (f0, f1) in enumerate([(75, 28), (62, 24), (85, 32)], 1):
    x = thud(1.8, f0, f1, 0.9 + 0.1 * i)
    tail = lp(noise(1.8), 90); tail = env(tail, 0.05, 0.6) * 0.6
    save(f'stomp{i}', x + tail)

# --- Growth: rising rumble + bone/cloth stretching + swell (~3.5 s) ---
d = 3.5; tt = t(d)
# deep sweeping drone rising in pitch
f = 38 + 55 * (tt / d) ** 1.6
drone = np.sin(2 * np.pi * np.cumsum(f) / SR) + 0.5 * np.sin(2 * np.pi * np.cumsum(2 * f) / SR)
swell = np.sin(np.pi * np.clip(tt / d, 0, 1)) ** 1.5
drone *= swell
# filtered noise whoosh sweeping upward
wn = noise(d)
whoosh = np.zeros_like(wn)
seg = 20
for k in range(seg):
    a, b = int(k * len(wn) / seg), int((k + 1) * len(wn) / seg)
    c = 150 + 1800 * (k / seg) ** 1.5
    whoosh[a:b] = bp(wn, c * 0.6, c * 1.6)[a:b]
whoosh *= swell * 0.5
# stretching creaks: random short, pitched-down friction bursts
creak = np.zeros_like(tt)
for _ in range(14):
    s = rng.uniform(0.2, d - 0.5); L = rng.uniform(0.08, 0.22)
    base = rng.uniform(180, 520)
    seg_t = t(L)
    c = np.sin(2 * np.pi * np.cumsum(base * (1 + 0.5 * np.sin(2 * np.pi * 30 * seg_t))) / SR)
    c = c * (rng.standard_normal(len(seg_t)) * 0.4 + 0.6) * np.sin(np.pi * seg_t / L)
    i0 = int(s * SR); creak[i0:i0 + len(c)] += c * 0.25
creak = lp(creak, 1800)
# finishing thump
final = np.zeros_like(tt)
th = thud(1.0, 60, 25, 0.8)
i0 = int(2.5 * SR); final[i0:i0 + len(th)] += th[:len(final) - i0] * 0.9
save('grow', drone * 0.9 + whoosh + creak + final)

# --- Shrink: reverse-ish downward sweep + sparkle (~1.8 s) ---
d = 1.8; tt = t(d)
f = 700 * np.exp(-tt * 1.4) + 60
sw = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-tt * 1.2)
sp = hp(noise(d), 4000) * env(np.ones_like(tt), 0.01, 0.4) * 0.12
save('shrink', sw * 0.8 + sp)

# --- Wood creak (house straining) ---
d = 2.2; tt = t(d)
base = 110 + 40 * np.sin(2 * np.pi * 0.7 * tt) + 25 * rng.standard_normal(len(tt)).cumsum() / 200
wood = np.sin(2 * np.pi * np.cumsum(base) / SR)
wood *= (0.5 + 0.5 * np.abs(np.sin(2 * np.pi * 17 * tt + 1.3)))   # stick-slip friction
wood = bp(wood + 0.4 * noise(d), 90, 1200)
wood *= np.sin(np.pi * tt / d) ** 0.7
save('wood_creak', wood)

# --- Wood snap / splinter crash ---
d = 1.6; tt = t(d)
snap = env(hp(noise(d), 700), 0.0005, 0.035) * 1.2
for _ in range(9):
    s = rng.uniform(0.02, 0.5); i0 = int(s * SR); L = int(SR * rng.uniform(0.02, 0.08))
    b = bp(noise(0.1), rng.uniform(300, 1400), rng.uniform(1800, 4500))[:L]
    snap[i0:i0 + L] += b * np.exp(-np.arange(L) / (L * 0.4)) * rng.uniform(0.3, 0.8)
low = env(lp(noise(d), 260), 0.002, 0.28)
save('wood_snap', snap + low * 0.9)

# --- Crumble / debris rain ---
d = 2.4; tt = t(d)
base = lp(noise(d), 500) * env(np.ones_like(tt), 0.01, 0.9)
clicks = np.zeros_like(tt)
for _ in range(110):
    s = rng.exponential(0.55); s = min(s, d - 0.1); i0 = int(s * SR)
    L = int(SR * rng.uniform(0.005, 0.03))
    c = bp(noise(0.05), rng.uniform(500, 1500), rng.uniform(2500, 7000))[:L]
    clicks[i0:i0 + L] += c * np.exp(-np.arange(L) / (L * 0.3)) * rng.uniform(0.2, 1.0)
save('crumble', base * 0.8 + clicks * 0.8)

# --- Glass shatter (windows) ---
d = 1.4; tt = t(d)
g = env(hp(noise(d), 2500), 0.0005, 0.12) * 1.0
for _ in range(60):
    s = rng.uniform(0.0, 0.9); i0 = int(s * SR); L = int(SR * 0.04)
    f0 = rng.uniform(3000, 9000)
    tk = np.arange(L) / SR
    g[i0:i0 + L] += np.sin(2 * np.pi * f0 * tk) * np.exp(-tk * 120) * rng.uniform(0.1, 0.5)
save('glass_break', g)

print(sorted(os.listdir(OUT)))
