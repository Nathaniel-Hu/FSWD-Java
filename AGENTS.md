# Project

This is a project for full-stack web development, with backend development in Java based on the Spring framework. The goal of this project is to both refresh and improve upon my domain knowledge, as well as gain experience in using AI tools to assist in software development.

# Code Style

- use 4-spaced indentation
- keep every line of Java, comments included, within 120 characters
- give every `switch` statement a `default` case
- follow the rest of the Checkstyle rules in `checkstyle.xml`

# Pull Request Checks

Every pull request must pass two GitHub Actions checks (`.github/workflows/ci.yml`) before it can be merged into `main`:

- `test`: runs `./mvnw -B verify`, which builds the project and runs all unit tests
- `lint`: runs `./mvnw -B checkstyle:check`, which checks the Java code against `checkstyle.xml`

Before you finish any change to the code:

- run both commands and make sure they pass
- if a check fails, fix the code rather than weakening the check: don't change `checkstyle.xml`, the Checkstyle settings in `pom.xml` or the workflow, add `@SuppressWarnings("checkstyle:...")`, or skip or delete tests unless I ask you to
- if a check fails for a reason unrelated to your change, tell me instead of working around it