package com.nathanielhu.fswd.user;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A required email address. Combines several checks into one annotation with one message. */
@NotNull
@Size(max = UserAccount.EMAIL_MAX)
@Email(regexp = "[^@\\s]+@[^@\\s]+\\.[^@\\s]+") // @Email alone would accept "me@example"
@ReportAsSingleViolation
@Constraint(validatedBy = {})
@Target({ ElementType.FIELD, ElementType.PARAMETER })
@Retention(RetentionPolicy.RUNTIME)
@interface ValidEmail {

    String message() default "Enter a valid email address.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
