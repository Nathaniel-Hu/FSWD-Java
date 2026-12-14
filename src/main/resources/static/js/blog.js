// Blog page, admin only: creates, edits and deletes posts through the REST API (BlogPostApiController).
// The server renders the posts, so after a post is saved the page reloads to show it.
(function () {
    const form = document.getElementById("blog-form");
    const formHeading = document.getElementById("blog-form-heading");
    const formStatus = document.getElementById("blog-form-status");
    const submitButton = document.getElementById("blog-form-submit");
    const cancelButton = document.getElementById("blog-form-cancel");
    const status = document.getElementById("blog-status");
    const emptyMessage = document.getElementById("blog-empty");
    const LOGIN_EXPIRED = "Your login has expired. Please log in again (copy any unsaved text first).";

    // The id of the post being edited, or null when the form is writing a new one
    let editingId = null;

    // The form's text when it was last filled or cleared, to notice unsaved changes
    let originalText = formText();

    function formText() {
        return JSON.stringify([form.elements.title.value, form.elements.body.value]);
    }

    // /api/posts, or /api/posts/{id} for one post
    function apiUrl(id) {
        return id ? form.dataset.api + "/" + encodeURIComponent(id) : form.dataset.api;
    }

    // Every request that changes data must include the CSRF token, or Spring Security rejects it (403)
    function headers(extra) {
        return Object.assign({ [form.dataset.csrfHeader]: form.dataset.csrfToken }, extra);
    }

    // ---------- The form ----------

    function showFieldErrors(errors) {
        form.querySelectorAll("[data-error-for]").forEach(function (span) {
            const name = span.dataset.errorFor;
            span.textContent = errors[name] || "";
            if (errors[name]) {
                form.elements[name].setAttribute("aria-invalid", "true");
            } else {
                form.elements[name].removeAttribute("aria-invalid");
            }
        });
    }

    // Quick feedback from the browser's own checks; the server checks everything again
    function browserErrors() {
        const errors = {};
        ["title", "body"].forEach(function (name) {
            const input = form.elements[name];
            if (!input.checkValidity()) {
                errors[name] = input.validationMessage;
            } else if (input.value.trim() === "") {
                errors[name] = "Must not be blank.";
            }
        });
        return errors;
    }

    function startEditing(post) {
        editingId = String(post.id);
        form.elements.title.value = post.title;
        form.elements.body.value = post.body;
        originalText = formText();
        showFieldErrors({});
        formStatus.textContent = "";
        formHeading.textContent = "Edit “" + post.title + "”";
        submitButton.textContent = "Save changes";
        cancelButton.hidden = false;
        formHeading.scrollIntoView({ behavior: "smooth", block: "start" });
        form.elements.title.focus({ preventScroll: true });
    }

    function stopEditing() {
        editingId = null;
        form.reset();
        originalText = formText();
        showFieldErrors({});
        formStatus.textContent = "";
        formHeading.textContent = "Write a post";
        submitButton.textContent = "Publish post";
        cancelButton.hidden = true;
    }

    cancelButton.addEventListener("click", stopEditing);

    // Submitting the form: POST a new post, or PUT changes when editing
    form.addEventListener("submit", async function (event) {
        event.preventDefault(); // Send with fetch instead of a normal form submit
        formStatus.textContent = "";

        const errors = browserErrors();
        showFieldErrors(errors);
        if (Object.keys(errors).length > 0) {
            formStatus.textContent = "Please fix the highlighted fields.";
            return;
        }

        const editing = editingId !== null;
        submitButton.disabled = true;
        try {
            const response = await fetch(apiUrl(editingId), {
                method: editing ? "PUT" : "POST",
                headers: headers({ "Content-Type": "application/json", Accept: "application/json" }),
                body: JSON.stringify({ title: form.elements.title.value, body: form.elements.body.value }),
            });

            if (response.ok) {
                const saved = await response.json();
                stopEditing();
                // Reload, scrolled to the saved post rather than to where the page was before
                history.scrollRestoration = "manual";
                history.replaceState(null, "", "#post-" + saved.id);
                window.location.reload();
            } else if (response.status === 400) {
                const problem = await response.json();
                showFieldErrors(problem.errors || {});
                formStatus.textContent = "Please fix the highlighted fields.";
            } else if (response.status === 404) {
                // Keep the text in the form, so it can still be published as a new post
                editingId = null;
                formHeading.textContent = "Write a post";
                submitButton.textContent = "Publish post";
                cancelButton.hidden = true;
                formStatus.textContent = "That post was deleted. You can publish this text as a new post instead.";
            } else if (response.status === 401 || response.status === 403) {
                formStatus.textContent = LOGIN_EXPIRED;
            } else {
                throw new Error("HTTP " + response.status);
            }
        } catch (e) {
            formStatus.textContent = "Couldn't save the post. Please try again.";
        } finally {
            submitButton.disabled = false;
        }
    });

    // After that reload, the browser doesn't scroll to the #post-... in the URL by itself
    const savedPost = document.getElementById(window.location.hash.slice(1));
    if (savedPost) {
        savedPost.scrollIntoView();
    }

    // ---------- "Edit" and "Delete" on each post ----------

    function removeFromPage(article) {
        if (editingId === article.dataset.id) {
            stopEditing();
        }
        article.remove();
        emptyMessage.hidden = document.querySelector(".blog-post") !== null;
    }

    // Loads the post's current text into the form
    async function edit(article) {
        if (formText() !== originalText && !window.confirm("Discard the unsaved text in the form and edit this post?")) {
            return;
        }
        const response = await fetch(apiUrl(article.dataset.id), { headers: { Accept: "application/json" } });
        if (response.status === 404) {
            removeFromPage(article);
            status.textContent = "That post no longer exists.";
        } else if (response.ok) {
            startEditing(await response.json());
        } else {
            throw new Error("HTTP " + response.status);
        }
    }

    async function remove(article) {
        const title = article.querySelector(".blog-post-title").textContent;
        if (!window.confirm("Delete “" + title + "” and its comments? This can't be undone.")) {
            return;
        }
        const response = await fetch(apiUrl(article.dataset.id), { method: "DELETE", headers: headers() });
        // 404 means it was already gone, which is the result we wanted anyway
        if (response.status === 204 || response.status === 404) {
            removeFromPage(article);
            status.textContent = "Deleted “" + title + "”.";
        } else if (response.status === 401 || response.status === 403) {
            window.alert(LOGIN_EXPIRED);
        } else {
            throw new Error("HTTP " + response.status);
        }
    }

    document.querySelectorAll(".blog-post [data-action]").forEach(function (button) {
        button.addEventListener("click", async function () {
            const action = button.dataset.action;
            status.textContent = "";
            button.disabled = true;
            try {
                await (action === "edit" ? edit : remove)(button.closest(".blog-post"));
            } catch (e) {
                // An alert, because the post may be far down the page from the status line
                window.alert("Couldn't " + action + " the post. Please try again.");
            } finally {
                button.disabled = false;
            }
        });
    });
})();
