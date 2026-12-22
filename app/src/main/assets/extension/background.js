"use strict";

const NATIVE_APP_ID = "ghostfox_profile";

let activeProfile = {
  name: "OnePlus 12R",
  hardwareConcurrency: 8,
  canvasNoiseSeed: 1
};

// Maintain a live port so Kotlin can push updated DeviceProfile parameters whenever New ID is clicked.
let nativePort = null;

function connectToHost() {
  try {
    nativePort = browser.runtime.connectNative(NATIVE_APP_ID);
    nativePort.onMessage.addListener((message) => {
      if (message && message.type === "SET_PROFILE" && message.profile) {
        activeProfile = message.profile;
      }
    });
    nativePort.onDisconnect.addListener(() => {
      nativePort = null;
    });
    nativePort.postMessage({ type: "BG_READY" });
  } catch (err) {
    console.warn("GhostFox background native connection failed:", err);
  }
}

// Serve cached profile to content scripts requesting it as a fast fallback.
browser.runtime.onMessage.addListener((message) => {
  if (message && message.type === "GET_CACHED_PROFILE") {
    return Promise.resolve(activeProfile);
  }
  return undefined;
});

connectToHost();
