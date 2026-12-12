// Scripture page: talks to the REST API (ScriptureApiController).
//   - "Show another" asks for a different random scripture:  GET    /api/scriptures/random
//   - Admins only:
//       "Add a scripture" form saves a new one:              POST   /api/scriptures
//       "Edit" loads the shown one into the form:           GET    /api/scriptures/{id}
//         ...and "Save changes" replaces it:                PUT    /api/scriptures/{id}
//       "Delete" removes the shown one:                     DELETE /api/scriptures/{id}
// The first scripture is rendered by the server, so the page still shows one without JavaScript.
(function () {
    const figure = document.getElementById("scripture");
    const emptyMessage = document.getElementById("scripture-empty");
    const nextButton = document.getElementById("scripture-next");
    const status = document.getElementById("scripture-status");
    const form = document.getElementById("scripture-form");

    // Only in the page for a logged-in admin (otherwise null)
    const editButton = document.getElementById("scripture-edit");
    const deleteButton = document.getElementById("scripture-delete");
    const adminButtons = [editButton, deleteButton].filter(Boolean);

    // ---------- Showing a scripture ----------

    // textContent (never innerHTML) so scripture text is always shown as plain text
    function setText(id, value) {
        const element = document.getElementById(id);
        element.textContent = value || "";
        element.hidden = !value;
    }

    function show(scripture) {
        figure.dataset.id = scripture.id;
        setText("scripture-text", scripture.text);
        setText("scripture-reference", scripture.reference);
        setText("scripture-translation", scripture.translation);
        setText("scripture-note", scripture.note);
        figure.hidden = false;
        emptyMessage.hidden = true;
        nextButton.hidden = false;
        adminButtons.forEach((button) => (button.hidden = false));
    }

    // After the last scripture is deleted
    function showEmpty() {
        delete figure.dataset.id;
        figure.hidden = true;
        emptyMessage.hidden = false;
        nextButton.hidden = true;
        adminButtons.forEach((button) => (button.hidden = true));
    }

    function shownId() {
        return figure.dataset.id || null;
    }

    function shownReference() {
        return document.getElementById("scripture-reference").textContent;
    }

    // Shows a random scripture other than excludeId (if given), or the empty message if there are none
    async function showRandom(excludeId) {
        let url = figure.dataset.api;
        if (excludeId) {
            url += "?excludeId=" + encodeURIComponent(excludeId);
        }
        const response = await fetch(url, { headers: { Accept: "application/json" } });
        if (response.status === 404) {
            showEmpty();
        } else if (response.ok) {
            show(await response.json());
        } else {
            throw new Error("HTTP " + response.status);
        }
    }

    nextButton.addEventListener("click", async function () {
        nextButton.disabled = true;
        status.textContent = "";
        try {
            // Ask for a different scripture than the one currently shown
            await showRandom(shownId());
        } catch (e) {
            status.textContent = "Couldn't load another scripture. Please try again.";
        } finally {
            nextButton.disabled = false;
        }
    });

    // ---------- Admin: add, edit and delete (only on the page for a logged-in admin) ----------

    if (!form) {
        return;
    }

    const formHeading = document.getElementById("scripture-form-heading");
    const formStatus = document.getElementById("scripture-form-status");
    const submitButton = document.getElementById("scripture-form-submit");
    const cancelButton = document.getElementById("scripture-form-cancel");
    const LOGIN_EXPIRED = "Your login has expired. Please reload the page and log in again.";

    // The id of the scripture being edited, or null when the form is adding a new one
    let editingId = null;

    // /api/scriptures, or /api/scriptures/{id} for one scripture
    function apiUrl(id) {
        return id ? form.dataset.api + "/" + encodeURIComponent(id) : form.dataset.api;
    }

    // Every request that changes data must include the CSRF token, or Spring Security rejects it (403)
    function headers(extra) {
        return Object.assign({ [form.dataset.csrfHeader]: form.dataset.csrfToken }, extra);
    }

    // Form fields -> the JSON the API expects (see ScriptureRequest.java).
    // Empty optional fields are sent as null.
    function readForm() {
        const value = (name) => form.elements[name].value.trim();
        const number = (name) => (value(name) === "" ? null : Number(value(name)));
        return {
            book: value("book"),
            chapter: number("chapter"),
            verseStart: number("verseStart"),
            verseEnd: number("verseEnd"),
            text: value("text"),
            translation: value("translation") || null,
            note: value("note") || null,
        };
    }

    // The reverse of readForm(): puts a scripture from the API into the form fields
    function fillForm(scripture) {
        ["book", "chapter", "verseStart", "verseEnd", "text", "translation", "note"].forEach(function (name) {
            const value = scripture[name];
            form.elements[name].value = value === null || value === undefined ? "" : value;
        });
    }

    // Each error message sits under its field, in a span whose data-error-for lists the
    // field name(s) the server may report it under.
    function showFieldErrors(errors) {
        form.querySelectorAll("[data-error-for]").forEach(function (span) {
            const names = span.dataset.errorFor.split(" ");
            const message = names.map((name) => errors[name]).find(Boolean) || "";
            span.textContent = message;
            const input = span.parentElement.querySelector("input, textarea");
            if (message) {
                input.setAttribute("aria-invalid", "true");
            } else {
                input.removeAttribute("aria-invalid");
            }
        });
    }

    // Uses the browser's own checks (required, min, maxlength) for quick feedback; the
    // server checks everything again, since anyone could call the API directly.
    function browserErrors() {
        const errors = {};
        Array.from(form.elements).forEach(function (input) {
            if (input.name && !input.checkValidity()) {
                errors[input.name] = input.validationMessage;
            }
        });
        const data = readForm();
        if (data.verseEnd !== null && data.verseStart !== null && data.verseEnd < data.verseStart) {
            errors.verseEnd = "Must not be less than the first verse.";
        }
        return errors;
    }

    // Switches the form between "add a new scripture" and "edit an existing one"
    function startEditing(scripture) {
        editingId = String(scripture.id);
        fillForm(scripture);
        showFieldErrors({});
        formStatus.textContent = "";
        formHeading.textContent = "Edit " + scripture.reference;
        submitButton.textContent = "Save changes";
        cancelButton.hidden = false;
        formHeading.scrollIntoView({ behavior: "smooth", block: "start" });
        form.elements.book.focus({ preventScroll: true });
    }

    function stopEditing() {
        editingId = null;
        form.reset();
        showFieldErrors({});
        formHeading.textContent = "Add a scripture";
        submitButton.textContent = "Add scripture";
        cancelButton.hidden = true;
    }

    cancelButton.addEventListener("click", function () {
        stopEditing();
        formStatus.textContent = "";
    });

    // "Edit": load the shown scripture's full details, then fill the form with them
    editButton.addEventListener("click", async function () {
        const id = shownId();
        status.textContent = "";
        editButton.disabled = true;
        try {
            const response = await fetch(apiUrl(id), { headers: { Accept: "application/json" } });
            if (response.status === 404) {
                status.textContent = "That scripture no longer exists.";
                await showRandom(null);
            } else if (response.ok) {
                startEditing(await response.json());
            } else {
                throw new Error("HTTP " + response.status);
            }
        } catch (e) {
            status.textContent = "Couldn't load the scripture for editing. Please try again.";
        } finally {
            editButton.disabled = false;
        }
    });

    // "Delete": ask first, delete the shown scripture, then show a different one
    deleteButton.addEventListener("click", async function () {
        const id = shownId();
        const reference = shownReference();
        if (!window.confirm("Delete " + reference + "? This can't be undone.")) {
            return;
        }
        status.textContent = "";
        deleteButton.disabled = true;
        try {
            const response = await fetch(apiUrl(id), { method: "DELETE", headers: headers() });
            // 404 means it was already gone, which is the result we wanted anyway
            if (response.status === 204 || response.status === 404) {
                if (editingId === id) {
                    stopEditing();
                }
                await showRandom(null);
                status.textContent = "Deleted " + reference + ".";
            } else if (response.status === 401 || response.status === 403) {
                status.textContent = LOGIN_EXPIRED;
            } else {
                throw new Error("HTTP " + response.status);
            }
        } catch (e) {
            status.textContent = "Couldn't delete the scripture. Please try again.";
        } finally {
            deleteButton.disabled = false;
        }
    });

    // Submitting the form: POST a new scripture, or PUT changes when editing
    form.addEventListener("submit", async function (event) {
        event.preventDefault(); // Send with fetch instead of reloading the page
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
                body: JSON.stringify(readForm()),
            });

            // POST answers 201 Created; PUT answers 200 OK
            if (response.status === (editing ? 200 : 201)) {
                const saved = await response.json();
                stopEditing();
                show(saved);
                formStatus.textContent = (editing ? "Saved changes to " : "Added ") + saved.reference + ".";
            } else if (response.status === 400) {
                const problem = await response.json();
                showFieldErrors(problem.errors || {});
                formStatus.textContent = "Please fix the highlighted fields.";
            } else if (editing && response.status === 404) {
                stopEditing();
                formStatus.textContent = "That scripture was deleted, so the changes couldn't be saved.";
            } else if (response.status === 401 || response.status === 403) {
                formStatus.textContent = LOGIN_EXPIRED;
            } else {
                throw new Error("HTTP " + response.status);
            }
        } catch (e) {
            formStatus.textContent = "Couldn't save the scripture. Please try again.";
        } finally {
            submitButton.disabled = false;
        }
    });
})();
