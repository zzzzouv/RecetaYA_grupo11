package com.recetaya.auth.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.UNAUTHORIZED)
public class CredencialException extends RuntimeException {
    public CredencialException() {
        super("Credenciales incorrectas");
    }
}