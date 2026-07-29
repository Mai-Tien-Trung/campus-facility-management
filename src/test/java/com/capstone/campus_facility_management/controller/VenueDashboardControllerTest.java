package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.dto.response.venueDashboard.VenueDashboardResponse;
import com.capstone.campus_facility_management.service.VenueDashboardService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VenueDashboardControllerTest {

    @Mock private VenueDashboardService venueDashboardService;

    private VenueDashboardController controller;

    @BeforeEach
    void setUp() {
        controller = new VenueDashboardController(venueDashboardService);
    }

    private VenueDashboardResponse sampleDashboardResponse() {
        return VenueDashboardResponse.builder()
                .totalVenues(10)
                .activeVenues(8)
                .totalBookings(50)
                .confirmedBookings(30)
                .completedBookings(15)
                .cancelledBookings(5)
                .utilizationRate(75.5)
                .build();
    }

    // ═══════════════════════════════════════════════════════════════════
    // GET DASHBOARD
    // ═══════════════════════════════════════════════════════════════════

    @Test
    @DisplayName("GET / should return dashboard statistics")
    void getDashboard_success() {
        when(venueDashboardService.getDashboardStatistics())
                .thenReturn(sampleDashboardResponse());

        ResponseEntity<ApiResponse<VenueDashboardResponse>> response = controller.getDashboard();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("Venue dashboard retrieved successfully.", response.getBody().getMessage());
        assertNotNull(response.getBody().getData());
        assertEquals(10, response.getBody().getData().getTotalVenues());
        assertEquals(8, response.getBody().getData().getActiveVenues());
        assertEquals(50, response.getBody().getData().getTotalBookings());
        assertEquals(75.5, response.getBody().getData().getUtilizationRate());
    }

    @Test
    @DisplayName("GET / should handle empty dashboard")
    void getDashboard_empty() {
        VenueDashboardResponse emptyResponse = VenueDashboardResponse.builder()
                .totalVenues(0)
                .activeVenues(0)
                .totalBookings(0)
                .confirmedBookings(0)
                .completedBookings(0)
                .cancelledBookings(0)
                .utilizationRate(0.0)
                .build();

        when(venueDashboardService.getDashboardStatistics()).thenReturn(emptyResponse);

        ResponseEntity<ApiResponse<VenueDashboardResponse>> response = controller.getDashboard();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody().getData());
        assertEquals(0, response.getBody().getData().getTotalVenues());
        assertEquals(0, response.getBody().getData().getUtilizationRate());
    }
}
