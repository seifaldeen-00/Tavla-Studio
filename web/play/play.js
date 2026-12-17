(function () {
  "use strict";

  const themeNames = [
    "Royal Walnut",
    "Midnight Emerald",
    "Ottoman Heritage",
    "Cyber Tavla",
    "Scandinavian Minimal"
  ];
  const status = document.getElementById("engine-status");
  const themeSelect = document.getElementById("game-theme");
  const pauseButton = document.getElementById("pause-button");
  let paused = false;

  function saveTheme(id) {
    try {
      localStorage.setItem("tavla.theme.v1", String(id));
      return true;
    } catch (error) {
      console.warn("Tavla Studio could not save the selected theme.", error);
      return false;
    }
  }

  function setTheme(id) {
    const result = Module.ccall("tavlaWebSetTheme", "number", ["number"], [id]);
    if (result === 0) {
      saveTheme(id);
      status.textContent = themeNames[id] + " is ready.";
      status.dataset.kind = "ready";
    } else if (result === 1) {
      status.textContent = "Theme applied, but your browser could not save the preference.";
      status.dataset.kind = "error";
    } else {
      status.textContent = "That table theme is not available.";
      status.dataset.kind = "error";
    }
  }

  function startGame(mode) {
    const side = Number(document.getElementById("human-side").value);
    const difficulty = Number(document.getElementById("difficulty").value);
    const result = Module.ccall(
      "tavlaWebStartGame",
      "number",
      ["number", "number", "number"],
      [mode, side, difficulty]
    );
    if (result !== 0) {
      status.textContent = "The game could not start because its settings were invalid.";
      status.dataset.kind = "error";
      return;
    }
    paused = false;
    pauseButton.textContent = "Pause";
    pauseButton.disabled = false;
    document.getElementById("canvas").focus();
    status.textContent = mode === 1
      ? "Game started. The opening roll decides who moves first."
      : "Local game started. The opening roll decides who moves first.";
    status.dataset.kind = "ready";
  }

  document.getElementById("start-ai").addEventListener("click", function () {
    startGame(1);
  });
  document.getElementById("start-local").addEventListener("click", function () {
    startGame(0);
  });
  themeSelect.addEventListener("change", function () {
    setTheme(Number(themeSelect.value));
  });
  pauseButton.addEventListener("click", function () {
    paused = !paused;
    const result = Module.ccall("tavlaWebSetPaused", "number", ["number"], [paused ? 1 : 0]);
    if (result !== 0) {
      paused = !paused;
      status.textContent = "The game could not change pause state.";
      status.dataset.kind = "error";
      return;
    }
    pauseButton.textContent = paused ? "Resume" : "Pause";
    status.textContent = paused ? "Game paused." : "Game resumed.";
    status.dataset.kind = "ready";
  });
  document.getElementById("fullscreen-button").addEventListener("click", function () {
    const canvas = document.getElementById("canvas");
    if (document.fullscreenElement) {
      document.exitFullscreen().catch(function (error) {
        console.error("Could not exit full screen.", error);
        status.textContent = "The browser could not exit full screen.";
        status.dataset.kind = "error";
      });
    } else if (canvas.requestFullscreen) {
      canvas.requestFullscreen().catch(function (error) {
        console.error("Could not enter full screen.", error);
        status.textContent = "Full screen is unavailable in this browser.";
        status.dataset.kind = "error";
      });
    } else {
      status.textContent = "Full screen is unavailable in this browser.";
      status.dataset.kind = "error";
    }
  });

  document.getElementById("difficulty").addEventListener("change", function () {
    document.getElementById("start-ai").setAttribute(
      "aria-label",
      "Start a game against the " + this.options[this.selectedIndex].text + " AI"
    );
  });
}());
