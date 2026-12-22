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
        // The words are in the button's data attributes, in the page's language (see fragments/layout.html)
        const text = button.dataset;
        button.textContent = next === "light" ? (text.light || "☀️ Light") : (text.dark || "🌙 Dark");
        button.setAttribute("aria-label", next === "light"
            ? (text.toLight || "Switch to light mode") : (text.toDark || "Switch to dark mode"));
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
