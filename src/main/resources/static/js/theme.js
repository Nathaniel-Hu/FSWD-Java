// Handles the dark/light theme toggle button.
// The initial theme is applied by the inline script in <head> to avoid a flash on load.
(function () {
    const STORAGE_KEY = "theme";
    const root = document.documentElement;
    const button = document.getElementById("theme-toggle");

    function currentTheme() {
        return root.dataset.theme === "light" ? "light" : "dark";
    }

    function updateButton() {
        const next = currentTheme() === "dark" ? "light" : "dark";
        button.textContent = next === "light" ? "☀️ Light" : "🌙 Dark";
        button.setAttribute("aria-label", "Switch to " + next + " mode");
    }

    button.addEventListener("click", function () {
        const next = currentTheme() === "dark" ? "light" : "dark";
        root.dataset.theme = next;
        try {
            localStorage.setItem(STORAGE_KEY, next);
        } catch (e) {
            // Storage may be unavailable (e.g. private browsing); toggle still works for this visit.
        }
        updateButton();
    });

    updateButton();
})();
