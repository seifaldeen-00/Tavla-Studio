(function () {
  "use strict";

  const storageKey = "tavla.theme.v1";
  const themes = [
    { id: "royal-walnut", name: "ROYAL WALNUT" },
    { id: "midnight-emerald", name: "MIDNIGHT EMERALD" },
    { id: "ottoman-heritage", name: "OTTOMAN HERITAGE" },
    { id: "cyber-tavla", name: "CYBER TAVLA" },
    { id: "scandinavian", name: "SCANDINAVIAN" }
  ];

  function readTheme() {
    try {
      const saved = localStorage.getItem(storageKey);
      const namedIndex = themes.findIndex(function (theme) { return theme.id === saved; });
      if (namedIndex >= 0) return themes[namedIndex].id;
      const numericIndex = Number(saved);
      return Number.isInteger(numericIndex) && numericIndex >= 0 && numericIndex < themes.length
        ? themes[numericIndex].id
        : themes[0].id;
    } catch (error) {
      console.warn("Tavla Studio could not read the saved theme.", error);
      return themes[0].id;
    }
  }

  function applyTheme(id, save) {
    if (!themes.some(function (theme) { return theme.id === id; })) {
      id = themes[0].id;
    }
    document.documentElement.dataset.theme = id;
    const index = themes.findIndex(function (theme) { return theme.id === id; });
    const name = document.getElementById("theme-preview-name");
    const count = document.getElementById("theme-preview-index");
    if (name) name.textContent = themes[index].name;
    if (count) count.textContent = String(index + 1).padStart(2, "0") + " / 05";
    document.querySelectorAll("[data-theme-choice]").forEach(function (button) {
      const selected = button.dataset.themeChoice === id;
      button.classList.toggle("is-selected", selected);
      button.setAttribute("aria-pressed", String(selected));
    });
    if (save) {
      try {
        localStorage.setItem(storageKey, String(index));
      } catch (error) {
        console.warn("Tavla Studio could not save the selected theme.", error);
      }
    }
  }

  applyTheme(readTheme(), true);
  document.querySelectorAll("[data-theme-choice]").forEach(function (button) {
    button.addEventListener("click", function () {
      applyTheme(button.dataset.themeChoice, true);
    });
  });

  fetch("./downloads/release.json", { cache: "no-cache" })
    .then(function (response) {
      if (!response.ok) throw new Error("The Windows release manifest is unavailable.");
      return response.json();
    })
    .then(function (release) {
      if (!release.filename || !release.sha256 || !release.version ||
          !Number.isSafeInteger(release.sizeBytes)) {
        throw new Error("The Windows release manifest is incomplete.");
      }
      const link = document.getElementById("download-link");
      link.href = "./downloads/" + release.filename;
      link.download = release.filename;
      link.hidden = false;
      document.getElementById("download-status").textContent =
        "Version " + release.version + " · " +
        (release.sizeBytes / 1024 / 1024).toFixed(2) + " MB · Windows 10/11 x64";
      document.getElementById("download-hash").textContent = release.sha256;
    })
    .catch(function (error) {
      console.warn("Tavla Studio could not load its Windows release details.", error);
      document.getElementById("download-status").textContent =
        "The Windows ZIP is not available in this site build yet.";
    });
}());
