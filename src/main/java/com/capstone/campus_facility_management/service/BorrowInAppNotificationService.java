package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowEmailType;
import com.capstone.campus_facility_management.entity.BorrowRequest;

/**
 * Phase 2 — persist in-app notification rows and push SSE events for borrow workflow.
 */
public interface BorrowInAppNotificationService {

    void notifyAdmins(BorrowEmailType emailType, BorrowRequest request);

    void notifyAdminsReminder(BorrowEmailType emailType, BorrowRequest request, String extraContext);

    void notifyRequester(BorrowEmailType emailType, BorrowRequest request);

    void notifyRequesterReminder(BorrowEmailType emailType, BorrowRequest request, String extraContext);
}
