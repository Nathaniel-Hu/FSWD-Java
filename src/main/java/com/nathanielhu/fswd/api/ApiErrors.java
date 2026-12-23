package com.nathanielhu.fswd.api;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.nathanielhu.fswd.i18n.SupportedLocales;

/**
 * Turns a failed validation on any of the REST APIs (scriptures, blog posts) into a 400
 * response that says which fields were wrong, in the standard "problem details" JSON
 * format (RFC 9457):
 *
 * <pre>
 * { "status": 400, "title": "Bad Request", "detail": "Some fields are invalid.",
 *   "errors": { "book": "Must not be blank." } }
 * </pre>
 *
 * The texts are in the visitor's language (the language cookie comes with the pages' requests to the API), from
 * the {@code api.*} and {@code validation.*} messages. The field names stay as they are, since code reads them.
 */
@RestControllerAdvice(annotations = RestController.class)
class ApiErrors {

    private final MessageSource messages;

    ApiErrors(MessageSource messages) {
        this.messages = messages;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidRequest(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new TreeMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));

        // The field messages were already put in the visitor's language when the fields were checked
        Locale locale = SupportedLocales.current();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                messages.getMessage("api.invalid.detail", null, locale));
        problem.setTitle(messages.getMessage("api.invalid.title", null, locale));
        problem.setProperty("errors", errors);
        return problem;
    }
}
