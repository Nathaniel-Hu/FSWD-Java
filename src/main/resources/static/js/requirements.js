// Sign-up and new-password forms: marks each requirement under a field as met or unmet while typing.
// The requirements and their patterns come from the server (see Requirement.java and
// fragments/requirements.html), which checks them again when the form is sent.
(function () {
    const lists = document.querySelectorAll(".requirements");

    function isMet(item, input) {
        const form = input.form;
        if (item.dataset.sameAs) {
            return input.value !== "" && input.value === form.elements[item.dataset.sameAs].value;
        }
        // The server ignores spaces around the username and email, but not in passwords
        const value = input.type === "password" ? input.value : input.value.trim();
        // The whole value must match, like Java's String.matches
        return new RegExp("^(?:" + item.dataset.pattern + ")$", "u").test(value);
    }

    function update(list, input) {
        let allMet = true;
        list.querySelectorAll("li").forEach(function (item) {
            const met = isMet(item, input);
            allMet = allMet && met;
            // An empty field isn't marked as wrong yet
            item.classList.toggle("met", met);
            item.classList.toggle("unmet", !met && input.value !== "");
            item.querySelector("[data-state]").textContent = met
                ? (list.dataset.met || "(met)") : (list.dataset.unmet || "(not met yet)");
        });
        // Makes the browser refuse to send the form, and point to this field
        input.setCustomValidity(allMet || input.value === ""
            ? "" : (list.dataset.invalid || "Please meet the requirements listed below this field."));
    }

    function updateAll(form) {
        lists.forEach(function (list) {
            const input = form.elements[list.dataset.field];
            if (input) {
                update(list, input);
            }
        });
    }

    // Every list is updated on each change, because "Password again" depends on "Password"
    new Set(Array.from(lists, (list) => list.closest("form"))).forEach(function (form) {
        form.addEventListener("input", () => updateAll(form));
        updateAll(form);
    });
    // Going back to this page can restore the fields' text without an "input" event
    window.addEventListener("pageshow", () => lists.forEach((list) => updateAll(list.closest("form"))));
})();
