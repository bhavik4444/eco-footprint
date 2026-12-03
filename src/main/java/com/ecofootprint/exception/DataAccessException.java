package com.ecofootprint.exception;

/**
 * [Unit III - Exception Handling: unchecked custom exception]
 *
 * An UNCHECKED exception (extends RuntimeException). We wrap the checked
 * java.sql.SQLException inside it so database errors don't have to be
 * declared on every single method, but the original cause is kept.
 */
public class DataAccessException extends RuntimeException {

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
