package com.capstone.campus_facility_management.dto.request.borrow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Payload to create a new borrow request.
 * Inherits event purpose, date range, and equipment lines from {@link BorrowRequestPayload}.
 * requesterId is resolved from the JWT token in the controller — it must NOT be sent in the body.
 */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
public class BorrowCreateRequest extends BorrowRequestPayload {
}
