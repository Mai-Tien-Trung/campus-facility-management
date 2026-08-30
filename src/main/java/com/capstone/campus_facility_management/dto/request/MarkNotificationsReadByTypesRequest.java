package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Body PATCH /notifications/my/read-by-types — chỉ đánh dấu type được chỉ định. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MarkNotificationsReadByTypesRequest {

    @NotEmpty(message = "Notification types are required")
    private List<String> types;
}
