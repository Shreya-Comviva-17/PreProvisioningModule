
package com.comviva.service;

public class UnknownCorrelationIdException extends RuntimeException {

    public UnknownCorrelationIdException(String message) {
        super(message);
    }
}
