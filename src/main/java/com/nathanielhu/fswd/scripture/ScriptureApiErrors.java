package com.nathanielhu.fswd.scripture;

import java.util.Map;
import java.util.TreeMap;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns a failed validation on the scripture API into a 400 response that says which
 * fields were wrong, in the standard "problem details" JSON format (RFC 9457):
 *
 * <pre>
 * { "status": 400, "title": "Bad Request", "detail": "Some fields are invalid.",
 *   "errors": { "book": "must not be blank" } }
 * </pre>
 */
@RestControllerAdvice(assignableTypes = ScriptureApiController.class)
class ScriptureApiErrors {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalidRequest(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new TreeMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Some fields are invalid.");
        problem.setProperty("errors", errors);
        return problem;
    }
}
