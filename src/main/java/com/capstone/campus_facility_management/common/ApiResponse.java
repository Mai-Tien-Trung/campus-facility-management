package com.capstone.campus_facility_management.common;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponse<T> {

    private boolean success;
    private T data;
    private String message;
    private List<String> errors;

    public static <T> ApiResponse<T> ok(T data, String message) {
        return ApiResponse                                                                                                                                                       .<T>builder()
                .success(true).data(data).message(message).build();
    }

    public static <T> ApiResponse<T> ok(String message) {
        return ApiResponse.<T>builder()
                .success(true).message(message).build();
    }

    public static <T> ApiResponse<T> fail(String message) {
        return ApiResponse.<T>builder()
                .success(false).message(message).build();
    }

    public static <T> ApiResponse<T> fail(String message, List<String> errors) {
        return ApiResponse.<T>builder()
                .success(false).message(message).errors(errors).build();
    }
}
