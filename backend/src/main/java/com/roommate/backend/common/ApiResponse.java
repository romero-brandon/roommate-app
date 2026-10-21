package com.roommate.backend.common;

import java.util.UUID;

public record ApiResponse<T>(T data, String requestId) {
    public static <T> ApiResponse<T> of (T data){
        return new ApiResponse<T>(data, UUID.randomUUID().toString());
    }
}