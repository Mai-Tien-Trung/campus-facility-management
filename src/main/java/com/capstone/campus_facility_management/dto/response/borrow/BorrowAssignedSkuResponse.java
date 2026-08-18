package com.capstone.campus_facility_management.dto.response.borrow;

import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

import java.util.UUID;

/**
 * Response for a single SKU assigned to a borrow detail line (BY_SERIAL equipment).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Data
public class BorrowAssignedSkuResponse {

    private UUID id;
    private UUID equipmentSkuId;
    private String skuCode;
    private ItemCondition returnCondition;
    /** Tình trạng người mượn báo cáo; {@link #returnCondition} là admin xác nhận. */
    private ItemCondition lecturerReturnCondition;
    /** User đã nộp trả SKU này, chờ admin. */
    @JsonProperty("returnSubmitted")
    private boolean returnSubmitted;
    /** Admin đã xác nhận nhận lại SKU này. */
    @JsonProperty("returnConfirmedByAdmin")
    private boolean returnConfirmedByAdmin;
}
