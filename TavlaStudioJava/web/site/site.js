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

  // The Windows download stays hidden until downloads/release.json lists a
  // real file with its version, size and SHA-256.
  var copyButton = document.getElementById("copy-hash");
  fetch("./downloads/release.json", { cache: "no-cache" })
    .then(function (response) {
      if (!response.ok) throw new Error("The Windows release manifest is unavailable.");
      return response.json();
    })
    .then(function (release) {
      if (!release.filename || !/^[0-9a-f]{64}$/.test(release.sha256 || "") || !release.version ||
          !Number.isSafeInteger(release.sizeBytes) || !release.checksumFile) {
        throw new Error("The Windows release manifest is incomplete.");
      }
      var link = document.getElementById("download-link");
      link.href = "./downloads/" + release.filename;
      link.download = release.filename;
      link.removeAttribute("aria-disabled");
      link.hidden = false;
      document.getElementById("download-name").textContent = release.filename;
      document.getElementById("download-status").textContent =
        "Version " + release.version + " · " +
        (release.sizeBytes / 1024 / 1024).toFixed(1) + " MB (" + release.sizeBytes.toLocaleString("en-US") +
        " bytes) · Windows 10/11 x64" + (release.note ? " · " + release.note : "");
      document.getElementById("download-hash").textContent = release.sha256;
      var sumLink = document.getElementById("checksum-link");
      sumLink.href = "./downloads/" + release.checksumFile;
      sumLink.download = release.checksumFile;
      sumLink.hidden = false;
      copyButton.disabled = false;
      copyButton.addEventListener("click", function () {
        function done(ok) {
          copyButton.textContent = ok ? "Copied ✓" : "Select and copy the text above";
          setTimeout(function () { copyButton.textContent = "Copy checksum"; }, 2200);
        }
        if (navigator.clipboard && window.isSecureContext) {
          navigator.clipboard.writeText(release.sha256).then(function () { done(true); }, function () { done(false); });
        } else {
          var range = document.createRange();
          range.selectNodeContents(document.getElementById("download-hash"));
          var selection = window.getSelection();
          selection.removeAllRanges();
          selection.addRange(range);
          var ok = false;
          try { ok = document.execCommand("copy"); } catch (e) { ok = false; }
          done(ok);
        }
      });
    })
    .catch(function (error) {
      console.warn("Tavla Studio could not load its Windows release details.", error);
      document.getElementById("download-status").textContent =
        "The Windows ZIP is not available in this site build yet.";
    });
}());
