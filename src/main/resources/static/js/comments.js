// Blog page, logged-in users only: adds and deletes comments through the REST API (CommentApiController).
// The page is updated in place (no reload), so text typed in other forms isn't lost.
(function () {
    // Set on this file's <script> tag in blog.html
    const { csrfHeader, csrfToken } = document.currentScript.dataset;
    const template = document.getElementById("comment-template");
    const LOGIN_EXPIRED = "Your login has expired. Please log in again (copy any unsaved text first).";

    function headers(extra) {
        return Object.assign({ [csrfHeader]: csrfToken }, extra);
    }

    // textContent (never innerHTML), because comments can be written by anyone
    function addToPage(section, comment) {
        const item = template.content.firstElementChild.cloneNode(true);
        item.dataset.id = comment.id;
        item.querySelector(".comment-author").textContent = comment.author;
        const time = item.querySelector("time");
        time.dateTime = comment.createdAt;
        // The page's language (set by the language button); anything but Chinese keeps the English format
        const pageLanguage = document.documentElement.lang;
        time.textContent = new Date(comment.createdAt)
            .toLocaleDateString(pageLanguage.startsWith("zh") ? pageLanguage : "en-GB",
                { day: "numeric", month: "long", year: "numeric" });
        item.querySelector(".comment-text").textContent = comment.text;
        section.querySelector(".comment-list").append(item);
    }

    async function add(section, form) {
        const input = form.elements.text;
        const response = await fetch(section.dataset.api, {
            method: "POST",
            headers: headers({ "Content-Type": "application/json", Accept: "application/json" }),
            body: JSON.stringify({ text: input.value }),
        });
        if (response.status === 201) {
            addToPage(section, await response.json());
            form.reset();
            return "Comment added.";
        } else if (response.status === 400) {
            const problem = await response.json();
            return "Your comment " + ((problem.errors && problem.errors.text) || "isn't valid") + ".";
        } else if (response.status === 404) {
            return "This post has been deleted.";
        } else if (response.status === 401 || response.status === 403) {
            return LOGIN_EXPIRED;
        }
        throw new Error("HTTP " + response.status);
    }

    async function remove(section, item) {
        const url = section.dataset.api + "/" + encodeURIComponent(item.dataset.id);
        const response = await fetch(url, { method: "DELETE", headers: headers() });
        // 404 means it was already gone, which is the result we wanted anyway
        if (response.status === 204 || response.status === 404) {
            item.remove();
            return "Comment deleted.";
        } else if (response.status === 401 || response.status === 403) {
            return LOGIN_EXPIRED;
        }
        throw new Error("HTTP " + response.status);
    }

    document.querySelectorAll(".comments").forEach(function (section) {
        const form = section.querySelector(".comment-form");
        const status = section.querySelector(".form-status");

        // Runs add() or remove() with the button disabled, then shows the message it returns
        async function run(button, action, failureMessage) {
            status.textContent = "";
            button.disabled = true;
            try {
                status.textContent = await action();
            } catch (e) {
                status.textContent = failureMessage;
            } finally {
                button.disabled = false;
            }
        }

        form.addEventListener("submit", function (event) {
            event.preventDefault(); // Send with fetch instead of a normal form submit
            if (form.elements.text.value.trim() === "") {
                status.textContent = "Please write something first.";
                return;
            }
            run(form.querySelector("button"), () => add(section, form), "Couldn't add the comment. Please try again.");
        });

        // One listener on the section, so it also covers comments added later
        section.addEventListener("click", function (event) {
            const button = event.target.closest(".comment-delete");
            if (button && window.confirm("Delete this comment? This can't be undone.")) {
                run(button, () => remove(section, button.closest(".comment")),
                    "Couldn't delete the comment. Please try again.");
            }
        });
    });
})();
