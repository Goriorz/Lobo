/* ============================================================================
 * LOBO DESKTOP — Off-Axis Window-Box 3D Spatial Parallax & Webcam Face Engine
 * ============================================================================
 * Production-ready 3D spatial camera processor for Windows & macOS Electron:
 *   1. Off-Axis Projection / True Depth Math:
 *      - Inverted virtual camera: moving your head LEFT shifts foreground cards
 *        and floating widgets RIGHT relative to the frame, while background
 *        layers (Z = -100px / -150px) move slowest with 1.18×–1.30× overscan
 *        and a strict mathematical edge-clipping guard.
 *      - Real physical Z-distance (FOV zoom) via Inter-Pupillary Distance (IPD)
 *        or face width so leaning closer dynamically expands perspective FOV.
 *      - True 3D frustum perspective tilt (rotateX, rotateY, dynamic perspective).
 *   2. Multi-Layer Z-Space Hierarchy & Dynamic Drop Shadows:
 *      - Emits GPU-composited CSS custom properties for Background (-100px),
 *        Deep Background (-150px), Midground (0px), Foreground Cards (+52px),
 *        and Floating Foreground Widgets (+76px) + opposite-direction shadows.
 *   3. Jitter Removal & Natural Physics Smoothing:
 *      - Exact Casiez et al. (CHI 2012) One-Euro Filter (1€) removes static
 *        micro-jitter while preserving zero-lag responsiveness on fast turns.
 *      - Analytical Critically Damped Spring (ζ = 1.0) at native 60–240Hz RAF.
 *      - Smooth hyperbolic tangent (tanh) soft-clamping near max head angle.
 *   4. Auto-Calibration & Graceful Edge Cases:
 *      - Auto-calibrates resting neutral posture on start or Re-Center click.
 *      - Smoothly glides back to (0, 0, 1.0) when tracking is lost in low light.
 * ============================================================================ */

(() => {
  // ── CENTRAL TUNING HUB — Adjust depth intensity, filter smoothness & calibration ──
  const PARALLAX_TUNING = {
    // One-Euro Filter (1€):
    // Lower ONE_EURO_MIN_CUTOFF_HZ (e.g. 0.6) => steadier when head is still.
    // Higher ONE_EURO_BETA (e.g. 0.75)        => snappier on fast head movements.
    ONE_EURO_MIN_CUTOFF_HZ: 0.85,
    ONE_EURO_BETA: 0.55,
    ONE_EURO_D_CUTOFF_HZ: 1.0,

    // Critically Damped Spring (ζ = 1.0) angular frequency (rad/s) for 60–240Hz display RAF:
    // Higher SPRING_OMEGA (e.g. 22) => tighter tracking; lower (e.g. 12) => floatier glide.
    SPRING_OMEGA: 17.5,
    // Gentler spring frequency used when gliding back to neutral center after face-tracking loss.
    LOST_RETURN_OMEGA: 4.8,

    // Smooth tanh soft-clamp limits (prevents robotic hard stops & exposed screen edges)
    SOFT_CLAMP_XY: 1.15,
    SOFT_CLAMP_Z: 0.62,
    SOFT_CLAMP_ROLL_DEG: 22,
    SOFT_CLAMP_ANGLE: 1.0,
    YAW_TILT_BLEND: 0.50,
    ROLL_HORIZON_WEIGHT: 0.34,
    Z_DISTANCE_ZOOM_GAIN: 1.18,

    // Virtual off-axis pinhole camera geometry (in CSS px):
    // Decrease EYE_DISTANCE_NEUTRAL_PX (e.g. 340) => deeper "hollow monitor" portal effect.
    // Increase EYE_DISTANCE_NEUTRAL_PX (e.g. 580) => subtler telephoto depth.
    EYE_DISTANCE_NEUTRAL_PX: 400,
    MAX_HEAD_TRAVEL_PX: 152,
    // Far-wall perspective compression so Background (-100px) always moves slower than Foreground (+52..+76px)
    BACKGROUND_PARALLAX_DAMPING: 0.42,

    // Multi-Layer Z-Space definitions (CSS px relative to monitor glass focal plane Z = 0)
    LAYERS: {
      DEEP_BACKGROUND: { zPx: -150, baseScale: 1.28, maxTiltDeg: 1.6 },
      BACKGROUND:      { zPx: -100, baseScale: 1.18, maxTiltDeg: 2.2 },
      MIDGROUND:       { zPx:    0, baseScale: 1.00, maxTiltDeg: 3.8 },
      FOREGROUND_CARD: { zPx:   52, baseScale: 1.00, maxTiltDeg: 10.5 },
      FOREGROUND_WID:  { zPx:   76, baseScale: 1.00, maxTiltDeg: 12.0 },
    },

    // Auto-calibration & low-light timeout
    CALIBRATION_FRAMES: 10,
    TRACKING_LOSS_TIMEOUT_MS: 650,
    IDLE_DRIFT_ALPHA: 0.0007,
  };

  // ── 1. Exact Casiez One-Euro Filter (1€) ──
  class OneEuroFilter1D {
    constructor(
      minCutoffHz = PARALLAX_TUNING.ONE_EURO_MIN_CUTOFF_HZ,
      beta = PARALLAX_TUNING.ONE_EURO_BETA,
      dCutoffHz = PARALLAX_TUNING.ONE_EURO_D_CUTOFF_HZ,
    ) {
      this.minCutoffHz = minCutoffHz;
      this.beta = beta;
      this.dCutoffHz = dCutoffHz;
      this.hasPrev = false;
      this.xPrev = 0;
      this.dxPrev = 0;
    }

    _alpha(dtSec, cutoffHz) {
      const tau = 1 / (2 * Math.PI * Math.max(cutoffHz, 0.01));
      return 1 / (1 + tau / Math.max(dtSec, 1e-4));
    }

    filter(value, dtSec) {
      const dt = Math.min(0.25, Math.max(0.002, dtSec || 0.033));
      if (!this.hasPrev) {
        this.hasPrev = true;
        this.xPrev = value;
        this.dxPrev = 0;
        return value;
      }
      const rawDx = (value - this.xPrev) / dt;
      const aD = this._alpha(dt, this.dCutoffHz);
      const dxHat = this.dxPrev + aD * (rawDx - this.dxPrev);
      this.dxPrev = dxHat;

      const cutoff = this.minCutoffHz + this.beta * Math.abs(dxHat);
      const aX = this._alpha(dt, cutoff);
      const xHat = this.xPrev + aX * (value - this.xPrev);
      this.xPrev = xHat;
      return xHat;
    }

    reset(initial = 0) {
      this.hasPrev = false;
      this.xPrev = initial;
      this.dxPrev = 0;
    }
  }

  // ── 2. Analytical Critically Damped Spring (ζ = 1.0) ──
  class CriticallyDampedSpring1D {
    constructor(initial = 0) {
      this.position = initial;
      this.velocity = 0;
    }

    step(target, dtSec, omega = PARALLAX_TUNING.SPRING_OMEGA) {
      const dt = Math.min(0.05, Math.max(0.0005, dtSec));
      const delta = this.position - target;
      const decay = Math.exp(-omega * dt);
      const newPos = target + (delta + (this.velocity + omega * delta) * dt) * decay;
      const newVel = (this.velocity - (this.velocity + omega * delta) * omega * dt) * decay;
      this.position = newPos;
      this.velocity = newVel;
      return newPos;
    }

    snap(value) {
      this.position = value;
      this.velocity = 0;
    }
  }

  function softClamp(value, limit) {
    if (limit <= 0) return 0;
    return limit * Math.tanh(value / limit);
  }

  function clamp(v, lo, hi) {
    return v < lo ? lo : v > hi ? hi : v;
  }

  // ── 3. Dual-Engine Webcam Face & Inter-Pupillary Distance (IPD) Tracker ──
  class DesktopWebcamFaceTracker {
    constructor(onSample, onStatusChange) {
      this.onSample = onSample;
      this.onStatusChange = onStatusChange;
      this.running = false;
      this.stream = null;
      this.video = null;
      this.canvas = null;
      this.ctx = null;
      this.detector = null;
      this.detectBusy = false;
      this.timer = null;
      this.engineMode = 'none'; // 'native-ipd' | 'native-box' | 'skin-fallback'
      this.nativeMissStreak = 0;
    }

    async start() {
      if (this.running) return true;
      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        this.onStatusChange?.('unavailable');
        return false;
      }

      this.onStatusChange?.('starting');
      try {
        this.stream = await navigator.mediaDevices.getUserMedia({
          video: {
            width: { ideal: 320 },
            height: { ideal: 240 },
            frameRate: { ideal: 30, max: 30 },
            facingMode: 'user',
          },
          audio: false,
        });
      } catch (err) {
        console.warn('[LoboSpatialParallax] Webcam unavailable/denied:', err?.name || err);
        this.onStatusChange?.('denied');
        return false;
      }

      this.running = true;
      this.video = document.createElement('video');
      this.video.muted = true;
      this.video.playsInline = true;
      this.video.srcObject = this.stream;

      try {
        await this.video.play();
      } catch (_) {}

      // Offscreen lightweight 64×48 canvas for universal zero-dependency skin-cluster fallback
      this.canvas = document.createElement('canvas');
      this.canvas.width = 64;
      this.canvas.height = 48;
      this.ctx = this.canvas.getContext('2d', { willReadFrequently: true });

      // Prefer hardware-accelerated Chromium Shape Detection API when available (macOS Vision / Windows)
      if (typeof window.FaceDetector === 'function') {
        try {
          this.detector = new window.FaceDetector({ fastMode: true, maxDetectedFaces: 1 });
        } catch (_) {
          this.detector = null;
        }
      }

      this.onStatusChange?.('calibrating');
      this._scheduleTick();
      return true;
    }

    stop() {
      this.running = false;
      if (this.timer) {
        clearTimeout(this.timer);
        this.timer = null;
      }
      if (this.stream) {
        try {
          this.stream.getTracks().forEach((tr) => tr.stop());
        } catch (_) {}
        this.stream = null;
      }
      if (this.video) {
        try {
          this.video.pause();
          this.video.srcObject = null;
        } catch (_) {}
        this.video = null;
      }
      this.detector = null;
      this.onStatusChange?.('off');
    }

    _scheduleTick() {
      if (!this.running) return;
      this.timer = setTimeout(() => this._processFrame(), 33); // ~30Hz webcam analysis
    }

    async _processFrame() {
      if (!this.running || !this.video || this.video.readyState < 2) {
        this._scheduleTick();
        return;
      }
      if (this.detectBusy) {
        this._scheduleTick();
        return;
      }

      this.detectBusy = true;
      try {
        const vw = this.video.videoWidth || 320;
        const vh = this.video.videoHeight || 240;
        let sample = null;

        // Engine A: Chromium Native FaceDetector (direct eye landmarks -> true IPD Z-distance!)
        if (this.detector && this.nativeMissStreak < 45) {
          try {
            const faces = await this.detector.detect(this.video);
            if (faces && faces.length > 0) {
              this.nativeMissStreak = 0;
              const face = faces[0];
              const box = face.boundingBox;
              const eyes = Array.isArray(face.landmarks)
                ? face.landmarks.filter((lm) => lm.type === 'eye' && lm.locations && lm.locations.length > 0)
                : [];

              let cx = box.x + box.width * 0.5;
              let cy = box.y + box.height * 0.5;
              let ipdNorm;
              let rollDeg = 0;
              let yawNorm = 0;

              if (eyes.length >= 2) {
                const e1 = eyes[0].locations[0];
                const e2 = eyes[1].locations[0];
                cx = (e1.x + e2.x) * 0.5;
                cy = (e1.y + e2.y) * 0.5;
                const ipdPx = Math.hypot(e2.x - e1.x, e2.y - e1.y);
                const diag = Math.hypot(vw, vh) || 1;
                ipdNorm = clamp((ipdPx / diag) * 2.6, 0.04, 0.95);
                // Mirrored head roll angle in degrees from left/right eye line
                const m1x = -e1.x, m2x = -e2.x;
                const dx = m2x >= m1x ? (m2x - m1x) : (m1x - m2x);
                const dy = m2x >= m1x ? (e2.y - e1.y) : (e1.y - e2.y);
                if (dx > 2) rollDeg = clamp((Math.atan2(dy, dx) * 180) / Math.PI, -35, 35);
                // Head yaw from eye midpoint asymmetry inside face box
                const boxCx = box.x + box.width * 0.5;
                yawNorm = clamp(-((cx - boxCx) / Math.max(10, box.width)) * 2.4, -1.2, 1.2);
                this.engineMode = 'native-ipd';
              } else {
                ipdNorm = clamp(Math.min(box.width, box.height) / Math.min(vw, vh), 0.06, 0.95);
                this.engineMode = 'native-box';
              }

              // Mirror X so moving your real head LEFT gives rawUx < 0!
              const rawUx = -((cx / vw - 0.5) * 2);
              const rawUy = (cy / vh - 0.5) * 2;
              sample = { ux: rawUx, uy: rawUy, ipdNorm, rollDeg, yawNorm, mode: this.engineMode };
            } else {
              this.nativeMissStreak++;
            }
          } catch (_) {
            // Shape Detection not supported on this OS/GPU build -> immediately switch to Engine B
            this.detector = null;
          }
        }

        // Engine B: Zero-dependency real-time YCbCr skin-tone face-cluster centroid + width tracker
        // Runs at <0.5ms on 64×48 canvas so every Windows/macOS webcam works smoothly!
        if (!sample && (!this.detector || this.nativeMissStreak >= 20)) {
          sample = this._detectSkinFaceCluster();
        }

        if (sample) {
          this.onSample(sample.ux, sample.uy, sample.ipdNorm, sample.rollDeg || 0, sample.yawNorm || 0, sample.mode);
        }
      } finally {
        this.detectBusy = false;
        this._scheduleTick();
      }
    }

    _detectSkinFaceCluster() {
      if (!this.ctx || !this.video) return null;
      const w = 64;
      const h = 48;
      this.ctx.drawImage(this.video, 0, 0, w, h);
      const data = this.ctx.getImageData(0, 0, w, h).data;

      // Pass 1: find skin-tone centroid in YCbCr color space (robust across lighting & skin tones)
      let sumW = 0;
      let sumX = 0;
      let sumY = 0;
      let sumX2 = 0;
      let sumY2 = 0;
      let sumXY = 0;
      let count = 0;

      for (let y = 2; y < h - 2; y++) {
        for (let x = 4; x < w - 4; x++) {
          const i = (y * w + x) * 4;
          const r = data[i];
          const g = data[i + 1];
          const b = data[i + 2];

          const Y = 0.299 * r + 0.587 * g + 0.114 * b;
          if (Y < 42 || Y > 242) continue; // Low light / blown-out ceiling filter
          const Cb = 128 - 0.168736 * r - 0.331264 * g + 0.5 * b;
          const Cr = 128 + 0.5 * r - 0.418688 * g - 0.081312 * b;

          if (Cb >= 77 && Cb <= 127 && Cr >= 133 && Cr <= 176) {
            // Gently weight upper-center region where a seated head normally sits
            const centerBias = 1.0 - 0.35 * Math.abs((x / w) - 0.5);
            sumW += centerBias;
            sumX += x * centerBias;
            sumY += y * centerBias;
            sumX2 += x * x * centerBias;
            sumY2 += y * y * centerBias;
            sumXY += x * y * centerBias;
            count++;
          }
        }
      }

      // Require a clear face cluster (prevents false lock in dark rooms => triggers graceful return to center!)
      if (count < 24 || sumW < 18) return null;

      const meanX = sumX / sumW;
      const meanY = sumY / sumW;
      const varX = Math.max(1, (sumX2 / sumW) - meanX * meanX);
      const varY = Math.max(1, (sumY2 / sumW) - meanY * meanY);
      const covXY = (sumXY / sumW) - meanX * meanY;
      const faceWidthNorm = clamp((Math.sqrt(varX) * 3.4) / w, 0.08, 0.85);
      // Principal-axis orientation of the vertical oval head cluster gives approximate roll angle
      const rollRad = 0.5 * Math.atan2(-2 * covXY, Math.max(0.5, varY - varX));
      const rollDeg = clamp((rollRad * 180) / Math.PI, -28, 28);

      // Mirror X so moving your head LEFT gives ux < 0!
      const rawUx = -((meanX / w - 0.5) * 2);
      const rawUy = (meanY / h - 0.5) * 2;
      this.engineMode = 'skin-fallback';
      return { ux: rawUx, uy: rawUy, ipdNorm: faceWidthNorm, rollDeg, yawNorm: 0, mode: 'skin-fallback' };
    }
  }

  // ── 4. Unified Desktop Spatial Parallax Controller ──
  const root = document.documentElement;
  const filterX = new OneEuroFilter1D();
  const filterY = new OneEuroFilter1D();
  const filterDist = new OneEuroFilter1D(0.72, 0.35, 1.0);
  const filterRoll = new OneEuroFilter1D(0.75, 0.42, 1.0);
  const filterYaw = new OneEuroFilter1D(0.80, 0.45, 1.0);

  const springX = new CriticallyDampedSpring1D(0);
  const springY = new CriticallyDampedSpring1D(0);
  const springDist = new CriticallyDampedSpring1D(1);
  const springRoll = new CriticallyDampedSpring1D(0);
  const springYaw = new CriticallyDampedSpring1D(0);

  const state = {
    enabled: localStorage.getItem('lobo.spatial3d') !== '0',
    faceTracking: localStorage.getItem('lobo.faceTrack3d') === '1',
    depthStrength: clamp(Number(localStorage.getItem('lobo.depthStrength') ?? 1.35) || 1.35, 0.5, 2.4),
    status: 'off',
    calibrated: false,
    faceLocked: false,
    calibCount: 0,
    sumX: 0,
    sumY: 0,
    sumIpd: 0,
    sumRoll: 0,
    sumYaw: 0,
    neutralX: 0,
    neutralY: 0,
    neutralIpd: 0.24,
    neutralRoll: 0,
    neutralYaw: 0,
    targetHeadX: 0,
    targetHeadY: 0,
    targetDistNorm: 1,
    targetRollDeg: 0,
    targetYaw: 0,
    lastFaceMs: 0,
    lastSampleMs: 0,
    lastMouseMs: 0,
    rafId: 0,
    lastRafMs: 0,
    onStatusCallbacks: new Set(),
  };

  function emitStatus(next) {
    if (state.status === next) return;
    state.status = next;
    state.onStatusCallbacks.forEach((cb) => {
      try { cb(next, state); } catch (_) {}
    });
  }

  function resetCalibration() {
    state.calibCount = 0;
    state.sumX = 0;
    state.sumY = 0;
    state.sumIpd = 0;
    state.sumRoll = 0;
    state.sumYaw = 0;
    state.calibrated = false;
    filterX.reset(0);
    filterY.reset(0);
    filterDist.reset(1);
    filterRoll.reset(0);
    filterYaw.reset(0);
    if (state.faceTracking && webcam.running) {
      emitStatus('calibrating');
    }
  }

  function onWebcamSample(rawUx, rawUy, rawIpd, rawRollDeg, rawYaw, mode) {
    const now = performance.now();
    const dt = state.lastSampleMs ? clamp((now - state.lastSampleMs) / 1000, 0.008, 0.15) : 0.033;
    state.lastSampleMs = now;

    if (state.calibCount < PARALLAX_TUNING.CALIBRATION_FRAMES) {
      state.sumX += rawUx;
      state.sumY += rawUy;
      state.sumIpd += rawIpd;
      state.sumRoll += rawRollDeg;
      state.sumYaw += rawYaw;
      state.calibCount++;
      state.neutralX = state.sumX / state.calibCount;
      state.neutralY = state.sumY / state.calibCount;
      state.neutralIpd = Math.max(0.05, state.sumIpd / state.calibCount);
      state.neutralRoll = state.sumRoll / state.calibCount;
      state.neutralYaw = state.sumYaw / state.calibCount;
      if (state.calibCount >= PARALLAX_TUNING.CALIBRATION_FRAMES) {
        state.calibrated = true;
      }
    } else {
      const dev = Math.abs(rawUx - state.neutralX) + Math.abs(rawUy - state.neutralY);
      if (dev < 0.09) {
        state.neutralX += (rawUx - state.neutralX) * PARALLAX_TUNING.IDLE_DRIFT_ALPHA;
        state.neutralY += (rawUy - state.neutralY) * PARALLAX_TUNING.IDLE_DRIFT_ALPHA;
        state.neutralIpd += (rawIpd - state.neutralIpd) * (PARALLAX_TUNING.IDLE_DRIFT_ALPHA * 0.45);
        state.neutralRoll += (rawRollDeg - state.neutralRoll) * PARALLAX_TUNING.IDLE_DRIFT_ALPHA;
        state.neutralYaw += (rawYaw - state.neutralYaw) * PARALLAX_TUNING.IDLE_DRIFT_ALPHA;
      }
    }

    const relHeadX = (rawUx - state.neutralX) * 2.55;
    const relHeadY = (rawUy - state.neutralY) * 2.55;
    const rawDistNorm = clamp(state.neutralIpd / Math.max(0.04, rawIpd), 0.52, 1.56);

    const fx = softClamp(filterX.filter(relHeadX, dt), PARALLAX_TUNING.SOFT_CLAMP_XY);
    const fy = softClamp(filterY.filter(relHeadY, dt), PARALLAX_TUNING.SOFT_CLAMP_XY);
    const zDelta = softClamp(1 - filterDist.filter(rawDistNorm, dt), PARALLAX_TUNING.SOFT_CLAMP_Z);
    const fRoll = softClamp(filterRoll.filter(rawRollDeg - state.neutralRoll, dt), PARALLAX_TUNING.SOFT_CLAMP_ROLL_DEG);
    const fYaw = softClamp(filterYaw.filter((rawYaw - state.neutralYaw) * 1.4, dt), PARALLAX_TUNING.SOFT_CLAMP_ANGLE);

    state.targetHeadX = fx;
    state.targetHeadY = fy;
    state.targetDistNorm = clamp(1 - zDelta, 0.52, 1.54);
    state.targetRollDeg = fRoll;
    state.targetYaw = fYaw;
    state.lastFaceMs = now;
    state.faceLocked = true;
    emitStatus(mode === 'native-ipd' ? 'locked-ipd' : 'locked-face');
  }

  const webcam = new DesktopWebcamFaceTracker(onWebcamSample, (st) => {
    if (st === 'denied' || st === 'unavailable') {
      state.faceTracking = false;
      localStorage.setItem('lobo.faceTrack3d', '0');
      emitStatus(st);
    } else if (st === 'starting' || st === 'calibrating') {
      emitStatus(st);
    } else if (st === 'off') {
      state.faceLocked = false;
      emitStatus(state.enabled ? 'mouse' : 'off');
    }
  });

  // Gentle cursor fallback ONLY when spatial3d is enabled and webcam face tracking is OFF
  window.addEventListener('mousemove', (e) => {
    if (!state.enabled || state.faceTracking) return;
    const now = performance.now();
    const dt = state.lastMouseMs ? clamp((now - state.lastMouseMs) / 1000, 0.004, 0.1) : 0.016;
    state.lastMouseMs = now;
    // Pointer on left side of screen emulates viewer peeking from the left (headX < 0)
    const rawHeadX = ((e.clientX / Math.max(window.innerWidth, 1)) - 0.5) * 1.45;
    const rawHeadY = ((e.clientY / Math.max(window.innerHeight, 1)) - 0.5) * 1.45;
    state.targetHeadX = softClamp(filterX.filter(rawHeadX, dt), 0.92);
    state.targetHeadY = softClamp(filterY.filter(rawHeadY, dt), 0.92);
    state.targetDistNorm = 1;
    state.targetRollDeg = 0;
    state.targetYaw = 0;
  }, { passive: true });

  document.addEventListener('mouseleave', () => {
    if (!state.faceTracking) {
      state.targetHeadX = 0;
      state.targetHeadY = 0;
      state.targetDistNorm = 1;
      state.targetRollDeg = 0;
      state.targetYaw = 0;
    }
  });

  function clearCssVars() {
    const s = root.style;
    root.classList.remove('spatial-3d-on');
    s.setProperty('--sp-persp', '1100px');
    s.setProperty('--px', '0');
    s.setProperty('--py', '0');
    s.setProperty('--bg-tx', '0px');
    s.setProperty('--bg-ty', '0px');
    s.setProperty('--bg-scale', '1');
    s.setProperty('--bg-rx', '0deg');
    s.setProperty('--bg-ry', '0deg');
    s.setProperty('--bg-rz', '0deg');
    s.setProperty('--dbg-tx', '0px');
    s.setProperty('--dbg-ty', '0px');
    s.setProperty('--dbg-scale', '1.18');
    s.setProperty('--mid-rx', '0deg');
    s.setProperty('--mid-ry', '0deg');
    s.setProperty('--mid-rz', '0deg');
    s.setProperty('--fg-tx', '0px');
    s.setProperty('--fg-ty', '0px');
    s.setProperty('--fg-scale', '1');
    s.setProperty('--fg-rx', '0deg');
    s.setProperty('--fg-ry', '0deg');
    s.setProperty('--fg-rz', '0deg');
    s.setProperty('--fg-shx', '0px');
    s.setProperty('--fg-shy', '24px');
    s.setProperty('--wid-tx', '0px');
    s.setProperty('--wid-ty', '0px');
    s.setProperty('--wid-rx', '0deg');
    s.setProperty('--wid-ry', '0deg');
    s.setProperty('--wid-rz', '0deg');
    s.setProperty('--wid-shx', '0px');
    s.setProperty('--wid-shy', '14px');
    s.setProperty('--sheen-x', '0px');
    s.setProperty('--sheen-y', '0px');
  }

  function computeOffAxisLayer(layer, headX, headY, distNorm, rollDeg, yawNorm, strength, vw, vh) {
    const zProx = clamp(1 - distNorm, -0.62, 0.72);
    const eyeZ = (PARALLAX_TUNING.EYE_DISTANCE_NEUTRAL_PX / Math.max(0.65, strength)) * clamp(distNorm, 0.52, 1.54);
    const zVal = layer.zPx * clamp(strength, 0.65, 1.75);
    const denom = Math.max(135, eyeZ - zVal);

    const rawProj = -zVal / denom;
    const projRatio = zVal < 0 ? rawProj * PARALLAX_TUNING.BACKGROUND_PARALLAX_DAMPING : rawProj;

    let tx = projRatio * headX * PARALLAX_TUNING.MAX_HEAD_TRAVEL_PX;
    let ty = projRatio * headY * PARALLAX_TUNING.MAX_HEAD_TRAVEL_PX * 0.85;

    // Palpable head-distance FOV magnification when leaning closer/farther
    const zWeight = zVal > 0 ? clamp(zVal / denom, 0.10, 0.55) : 0;
    const relScale = zVal >= 0
      ? clamp(1 + (0.14 + zWeight * 0.90) * zProx * PARALLAX_TUNING.Z_DISTANCE_ZOOM_GAIN, 0.88, 1.22)
      : clamp(1 + zProx * 0.09, 0.96, 1.14);
    const scale = layer.baseScale * relScale;

    if (zVal < 0 && scale > 1.01) {
      const maxSafeX = Math.max(8, vw * (scale - 1) * 0.38);
      const maxSafeY = Math.max(8, vh * (scale - 1) * 0.38);
      tx = softClamp(tx, maxSafeX);
      ty = softClamp(ty, maxSafeY);
    }

    const closeness = 1 / clamp(distNorm, 0.65, 1.40);
    const effYaw = headX + yawNorm * PARALLAX_TUNING.YAW_TILT_BLEND;
    const ry = -effYaw * layer.maxTiltDeg * closeness;
    const rx = headY * layer.maxTiltDeg * 0.85 * closeness;
    const rollWeight = zVal > 60 ? 1.1 : zVal > 10 ? 1.0 : zVal >= 0 ? 0.42 : 0.22;
    const rz = clamp(-rollDeg * PARALLAX_TUNING.ROLL_HORIZON_WEIGHT * rollWeight, -8.5, 8.5);
    return { tx, ty, scale, rx, ry, rz };
  }

  function frameLoop(nowMs) {
    if (!state.enabled) {
      state.rafId = 0;
      return;
    }

    const dt = state.lastRafMs ? clamp((nowMs - state.lastRafMs) / 1000, 0.002, 0.05) : 0.016;
    state.lastRafMs = nowMs;

    let tx = state.targetHeadX;
    let ty = state.targetHeadY;
    let tDist = state.targetDistNorm;
    let tRoll = state.targetRollDeg;
    let tYaw = state.targetYaw;
    let omega = PARALLAX_TUNING.SPRING_OMEGA;

    if (state.faceTracking) {
      const faceFresh = state.lastFaceMs > 0 && (nowMs - state.lastFaceMs) <= PARALLAX_TUNING.TRACKING_LOSS_TIMEOUT_MS;
      if (!faceFresh) {
        tx = 0; ty = 0; tDist = 1; tRoll = 0; tYaw = 0;
        omega = PARALLAX_TUNING.LOST_RETURN_OMEGA;
        if (state.faceLocked) {
          state.faceLocked = false;
          emitStatus('low-light');
        }
      }
    }

    const headX = springX.step(tx, dt, omega);
    const headY = springY.step(ty, dt, omega);
    const distNorm = springDist.step(tDist, dt, omega * 0.82);
    const rollDeg = springRoll.step(tRoll, dt, omega * 0.85);
    const yawNorm = springYaw.step(tYaw, dt, omega * 0.90);
    const strength = state.depthStrength;
    const vw = window.innerWidth || 1280;
    const vh = window.innerHeight || 800;

    const L = PARALLAX_TUNING.LAYERS;
    const bg = computeOffAxisLayer(L.BACKGROUND, headX, headY, distNorm, rollDeg, yawNorm, strength, vw, vh);
    const dbg = computeOffAxisLayer(L.DEEP_BACKGROUND, headX, headY, distNorm, rollDeg, yawNorm, strength, vw, vh);
    const mid = computeOffAxisLayer(L.MIDGROUND, headX, headY, distNorm, rollDeg, yawNorm, strength, vw, vh);
    const fg = computeOffAxisLayer(L.FOREGROUND_CARD, headX, headY, distNorm, rollDeg, yawNorm, strength, vw, vh);
    const wid = computeOffAxisLayer(L.FOREGROUND_WID, headX, headY, distNorm, rollDeg, yawNorm, strength * 0.55, vw, vh);

    const closeness = 1 / clamp(distNorm, 0.65, 1.40);
    const perspPx = Math.round(920 * Math.pow(clamp(distNorm, 0.60, 1.42), 1.22));

    const fgShX = headX * 26 * closeness * clamp(strength / 1.35, 0.5, 1.6);
    const fgShY = 26 + headY * 22 * closeness * clamp(strength / 1.35, 0.5, 1.6);
    const widShX = headX * 18 * closeness;
    const widShY = 14 + headY * 14 * closeness;

    const s = root.style;
    s.setProperty('--sp-persp', `${perspPx}px`);
    s.setProperty('--px', (-headX).toFixed(4));
    s.setProperty('--py', (-headY).toFixed(4));

    s.setProperty('--bg-tx', `${bg.tx.toFixed(2)}px`);
    s.setProperty('--bg-ty', `${bg.ty.toFixed(2)}px`);
    s.setProperty('--bg-scale', bg.scale.toFixed(4));
    s.setProperty('--bg-rx', `${bg.rx.toFixed(2)}deg`);
    s.setProperty('--bg-ry', `${bg.ry.toFixed(2)}deg`);
    s.setProperty('--bg-rz', `${bg.rz.toFixed(2)}deg`);

    s.setProperty('--dbg-tx', `${dbg.tx.toFixed(2)}px`);
    s.setProperty('--dbg-ty', `${dbg.ty.toFixed(2)}px`);
    s.setProperty('--dbg-scale', dbg.scale.toFixed(4));

    s.setProperty('--mid-rx', `${mid.rx.toFixed(2)}deg`);
    s.setProperty('--mid-ry', `${mid.ry.toFixed(2)}deg`);
    s.setProperty('--mid-rz', `${mid.rz.toFixed(2)}deg`);

    s.setProperty('--fg-tx', `${fg.tx.toFixed(2)}px`);
    s.setProperty('--fg-ty', `${fg.ty.toFixed(2)}px`);
    s.setProperty('--fg-scale', fg.scale.toFixed(4));
    s.setProperty('--fg-rx', `${fg.rx.toFixed(2)}deg`);
    s.setProperty('--fg-ry', `${fg.ry.toFixed(2)}deg`);
    s.setProperty('--fg-rz', `${fg.rz.toFixed(2)}deg`);
    s.setProperty('--fg-shx', `${fgShX.toFixed(1)}px`);
    s.setProperty('--fg-shy', `${fgShY.toFixed(1)}px`);

    s.setProperty('--wid-tx', `${clamp(wid.tx, -18, 18).toFixed(2)}px`);
    s.setProperty('--wid-ty', `${clamp(wid.ty, -10, 10).toFixed(2)}px`);
    s.setProperty('--wid-rx', `${(wid.rx * 0.42).toFixed(2)}deg`);
    s.setProperty('--wid-ry', `${(wid.ry * 0.42).toFixed(2)}deg`);
    s.setProperty('--wid-rz', `${(wid.rz * 0.35).toFixed(2)}deg`);
    s.setProperty('--wid-shx', `${widShX.toFixed(1)}px`);
    s.setProperty('--wid-shy', `${widShY.toFixed(1)}px`);

    s.setProperty('--sheen-x', `${(headX * 26).toFixed(1)}px`);
    s.setProperty('--sheen-y', `${(headY * 20).toFixed(1)}px`);

    state.rafId = requestAnimationFrame(frameLoop);
  }

  function startLoop() {
    if (!state.enabled) return;
    root.classList.add('spatial-3d-on');
    if (!state.rafId) {
      state.lastRafMs = 0;
      state.rafId = requestAnimationFrame(frameLoop);
    }
  }

  function stopLoop() {
    if (state.rafId) {
      cancelAnimationFrame(state.rafId);
      state.rafId = 0;
    }
    springX.snap(0);
    springY.snap(0);
    springDist.snap(1);
    springRoll.snap(0);
    springYaw.snap(0);
    clearCssVars();
  }

  const controller = {
    TUNING: PARALLAX_TUNING,

    getState() {
      return {
        enabled: state.enabled,
        faceTracking: state.faceTracking,
        depthStrength: state.depthStrength,
        status: state.status,
        calibrated: state.calibrated,
        faceLocked: state.faceLocked,
      };
    },

    onStatus(cb) {
      state.onStatusCallbacks.add(cb);
      return () => state.onStatusCallbacks.delete(cb);
    },

    setEnabled(on) {
      state.enabled = !!on;
      localStorage.setItem('lobo.spatial3d', state.enabled ? '1' : '0');
      if (state.enabled) {
        startLoop();
        if (state.faceTracking) {
          resetCalibration();
          webcam.start();
        } else {
          emitStatus('mouse');
        }
      } else {
        webcam.stop();
        stopLoop();
        emitStatus('off');
      }
    },

    async setFaceTracking(on) {
      const want = !!on;
      state.faceTracking = want;
      localStorage.setItem('lobo.faceTrack3d', want ? '1' : '0');
      if (want) {
        if (!state.enabled) {
          state.enabled = true;
          localStorage.setItem('lobo.spatial3d', '1');
        }
        startLoop();
        resetCalibration();
        return await webcam.start();
      } else {
        webcam.stop();
        state.targetHeadX = 0;
        state.targetHeadY = 0;
        state.targetDistNorm = 1;
        state.targetRollDeg = 0;
        state.targetYaw = 0;
        emitStatus(state.enabled ? 'mouse' : 'off');
        return false;
      }
    },

    setDepthStrength(val) {
      state.depthStrength = clamp(Number(val) || 1.35, 0.5, 2.4);
      localStorage.setItem('lobo.depthStrength', state.depthStrength.toFixed(2));
    },

    recenter() {
      resetCalibration();
      state.targetHeadX = 0;
      state.targetHeadY = 0;
      state.targetDistNorm = 1;
      state.targetRollDeg = 0;
      state.targetYaw = 0;
    },

    init() {
      if (state.enabled) {
        startLoop();
        if (state.faceTracking) {
          resetCalibration();
          webcam.start();
        } else {
          emitStatus('mouse');
        }
      } else {
        clearCssVars();
        emitStatus('off');
      }
    },
  };

  window.LoboSpatialParallax = controller;
})();
