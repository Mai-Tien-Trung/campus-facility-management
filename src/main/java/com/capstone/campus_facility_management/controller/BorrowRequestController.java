package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.request.BorrowCreateRequest;
import com.capstone.campus_facility_management.dto.response.BorrowResponse;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.service.IBorrowRequestService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/borrow-requests")
@RequiredArgsConstructor
public class BorrowRequestController {
@Autowired
    private  IBorrowRequestService borrowRequestService;

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<BorrowResponse>> createBorrowRequest(
            @Valid @RequestBody BorrowCreateRequest request,
            HttpServletRequest httpRequest) {

        UUID requesterId = (UUID) httpRequest.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        if (requesterId == null) {
            throw new BadRequestException("Unable to resolve authenticated user.");
        }

        BorrowResponse created = borrowRequestService.createBorrowRequest(request, requesterId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Borrow request submitted successfully."));
    }
}
