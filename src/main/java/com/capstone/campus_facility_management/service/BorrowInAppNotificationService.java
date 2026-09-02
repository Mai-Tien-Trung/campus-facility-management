package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowEmailType;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest;
import com.capstone.campus_facility_management.entity.BorrowExtensionRequest;
import com.capstone.campus_facility_management.entity.BorrowRequest;

/**
 * Phase 2 — persist in-app notification rows and push SSE events for borrow workflow.
 */
public interface BorrowInAppNotificationService {

    void notifyAdmins(BorrowEmailType emailType, BorrowRequest request);

    void notifyAdminsReminder(BorrowEmailType emailType, BorrowRequest request, String extraContext);

    void notifyRequester(BorrowEmailType emailType, BorrowRequest request);

    void notifyRequester(BorrowEmailType emailType, BorrowRequest request, String extraContext);

    void notifyRequesterReminder(BorrowEmailType emailType, BorrowRequest request, String extraContext);

    void notifyRequesterExtension(BorrowEmailType emailType, BorrowExtensionRequest extension, String body);

    void notifyAdminsExtensionConflict(BorrowExtensionRequest extension, String body);

    /** In-app cho workflow bàn giao A→B (tên + email người gửi/nhận trong body). */
    void notifyRequesterHandover(BorrowEmailType emailType, AssetHandoverRequest handover);
}
