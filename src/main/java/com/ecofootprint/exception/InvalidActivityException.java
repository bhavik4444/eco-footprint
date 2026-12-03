package com.ecofootprint.exception;

/**
 * [Unit III - Exception Handling: creating our own exception subclass]
 *
 * A CHECKED exception (it extends Exception, not RuntimeException).
 * Any method that can throw it must declare "throws InvalidActivityException",
 * so the compiler forces callers to handle bad user input.
 */
public class InvalidActivityException extends Exception {

    private final String field;

    public InvalidActivityException(String message) {
        this(message, null);
    }

    public InvalidActivityException(String message, String field) {
        super(message);          // [super keyword] calls Exception(String)
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
