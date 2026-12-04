package com.recetaya.auth.dto;

public record LoginResponse(
    String token,
    String tipo,
    Long id,
    String nombre,
    String email,
    String rol
) {}