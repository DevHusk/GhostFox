"use strict";

(function () {
  const NATIVE_APP_ID = "ghostfox_profile";

  // Build the self-contained script source that executes inside the page's MAIN world.
  function buildInjectionSource(profile) {
    const configJson = JSON.stringify({
      hardwareConcurrency: Number(profile.hardwareConcurrency) || 8,
      canvasNoiseSeed: Number(profile.canvasNoiseSeed) || 1
    });

    return `(function (cfg) {
      if (window.__ghostFoxShieldApplied) return;
      Object.defineProperty(window, "__ghostFoxShieldApplied", {
        value: true,
        enumerable: false,
        configurable: false,
        writable: false
      });

      // Preserve natural function.prototype.toString appearance for all patched functions.
      const nativeToString = Function.prototype.toString;
      const patchedNames = new WeakMap();
      const customToString = function toString() {
        if (patchedNames.has(this)) {
          return "function " + patchedNames.get(this) + "() { [native code] }";
        }
        return nativeToString.call(this);
      };
      patchedNames.set(customToString, "toString");
      Object.defineProperty(Function.prototype, "toString", {
        value: customToString,
        writable: true,
        configurable: true
      });

      // Override only navigator.hardwareConcurrency (Gecko does not implement deviceMemory).
      try {
        const hwGetter = function () { return cfg.hardwareConcurrency; };
        patchedNames.set(hwGetter, "get hardwareConcurrency");
        Object.defineProperty(Navigator.prototype, "hardwareConcurrency", {
          get: hwGetter,
          set: undefined,
          enumerable: true,
          configurable: true
        });
      } catch (_) {
        try {
          Object.defineProperty(navigator, "hardwareConcurrency", {
            value: cfg.hardwareConcurrency,
            enumerable: true,
            configurable: true
          });
        } catch (__) {}
      }

      // Deterministic per-session 32-bit hash mixer seeded by canvasNoiseSeed (1..5).
      function channelDelta(seed, globalPixelIndex, channel) {
        let h = Math.imul(seed ^ 0x9e3779b9, 0x85ebca6b);
        h = Math.imul(h ^ (globalPixelIndex * 31 + channel * 17), 0xc2b2ae35);
        h ^= h >>> 16;
        // Subtle -1, 0, or +1 nudge so visuals stay faithful while shifting the hash.
        return ((h >>> 0) % 3) - 1;
      }

      // Coordinate-based noise guarantees identical RGBA output across toDataURL, toBlob,
      // and full or cropped getImageData calls within the same session.
      function applyNoiseToImageData(imageData, startX, startY, canvasW, canvasH, seed) {
        if (!imageData || !canvasW || !canvasH) return imageData;
        const data = imageData.data;
        const subW = imageData.width;
        const subH = imageData.height;
        const step = Math.max(1, Math.floor((canvasW * canvasH) / 128));

        for (let ly = 0; ly < subH; ly++) {
          const gy = startY + ly;
          if (gy < 0 || gy >= canvasH) continue;
          const rowBase = gy * canvasW;
          for (let lx = 0; lx < subW; lx++) {
            const gx = startX + lx;
            if (gx < 0 || gx >= canvasW) continue;
            const globalPixelIndex = rowBase + gx;
            if (globalPixelIndex % step !== 0) continue;

            const offset = (ly * subW + lx) * 4;
            if (data[offset + 3] === 0) continue; // Leave fully transparent pixels intact.

            for (let c = 0; c < 3; c++) {
              const nextVal = data[offset + c] + channelDelta(seed, globalPixelIndex, c);
              data[offset + c] = nextVal < 0 ? 0 : nextVal > 255 ? 255 : nextVal;
            }
          }
        }
        return imageData;
      }

      // Capture originals before patching to prevent recursive double-noising.
      const originalToDataURL = HTMLCanvasElement.prototype.toDataURL;
      const originalToBlob = HTMLCanvasElement.prototype.toBlob;
      const originalGetImageData = CanvasRenderingContext2D.prototype.getImageData;

      function cloneWithNoise(canvas, seed) {
        const w = canvas.width;
        const h = canvas.height;
        if (!w || !h) return canvas;

        const copy = document.createElement("canvas");
        copy.width = w;
        copy.height = h;
        const ctx = copy.getContext("2d");
        if (!ctx) return canvas;

        ctx.drawImage(canvas, 0, 0);

        let imageData;
        try {
          imageData = originalGetImageData.call(ctx, 0, 0, w, h);
        } catch (_) {
          // Cross-origin tainted canvas — let original method throw SecurityError normally.
          return canvas;
        }

        applyNoiseToImageData(imageData, 0, 0, w, h, seed);
        ctx.putImageData(imageData, 0, 0);
        return copy;
      }

      const patchedToDataURL = function toDataURL() {
        try {
          const noisyCanvas = cloneWithNoise(this, cfg.canvasNoiseSeed);
          return originalToDataURL.apply(noisyCanvas, arguments);
        } catch (_) {
          return originalToDataURL.apply(this, arguments);
        }
      };
      patchedNames.set(patchedToDataURL, "toDataURL");
      Object.defineProperty(HTMLCanvasElement.prototype, "toDataURL", {
        value: patchedToDataURL,
        writable: true,
        configurable: true
      });

      const patchedToBlob = function toBlob() {
        try {
          const noisyCanvas = cloneWithNoise(this, cfg.canvasNoiseSeed);
          return originalToBlob.apply(noisyCanvas, arguments);
        } catch (_) {
          return originalToBlob.apply(this, arguments);
        }
      };
      patchedNames.set(patchedToBlob, "toBlob");
      Object.defineProperty(HTMLCanvasElement.prototype, "toBlob", {
        value: patchedToBlob,
        writable: true,
        configurable: true
      });

      const patchedGetImageData = function getImageData(sx, sy, sw, sh) {
        const imageData = originalGetImageData.apply(this, arguments);
        try {
          const canvas = this.canvas;
          if (canvas && canvas.width && canvas.height) {
            const x = Math.floor(Number(sx) || 0);
            const y = Math.floor(Number(sy) || 0);
            const w = Math.floor(Number(sw) || 0);
            const h = Math.floor(Number(sh) || 0);
            const startX = w < 0 ? x + w : x;
            const startY = h < 0 ? y + h : y;
            applyNoiseToImageData(imageData, startX, startY, canvas.width, canvas.height, cfg.canvasNoiseSeed);
          }
        } catch (_) {}
        return imageData;
      };
      patchedNames.set(patchedGetImageData, "getImageData");
      Object.defineProperty(CanvasRenderingContext2D.prototype, "getImageData", {
        value: patchedGetImageData,
        writable: true,
        configurable: true
      });
    })(${configJson});`;
  }

  function injectPageScript(profile) {
    if (!profile) return;
    const source = buildInjectionSource(profile);
    const parent = document.documentElement || document.head || document.body;
    if (!parent) {
      document.addEventListener("DOMContentLoaded", () => injectPageScript(profile), { once: true });
      return;
    }

    try {
      const script = document.createElement("script");
      script.textContent = source;
      parent.prepend(script);
      script.remove();
    } catch (_) {
      // Fallback safely if strict CSP blocks inline <script> injection.
    }
  }

  // Ask the session-specific Kotlin MessageDelegate for this session's active DeviceProfile.
  browser.runtime
    .sendNativeMessage(NATIVE_APP_ID, { type: "GET_PROFILE" })
    .then((profile) => {
      if (profile && profile.hardwareConcurrency) {
        injectPageScript(profile);
      } else {
        return browser.runtime.sendMessage({ type: "GET_CACHED_PROFILE" }).then(injectPageScript);
      }
    })
    .catch(() => {
      browser.runtime
        .sendMessage({ type: "GET_CACHED_PROFILE" })
        .then(injectPageScript)
        .catch(() => {});
    });
})();
