// Keeps "My Profile" right below the nav bar while the page scrolls (see .my-profile in styles.css).
// The nav bar gets taller when its links wrap on narrow screens, so its height is measured here.
(function () {
    const header = document.querySelector(".site-header");
    new ResizeObserver(() => {
        const height = header.getBoundingClientRect().height;
        document.documentElement.style.setProperty("--header-height", `${height}px`);
    }).observe(header);
})();
