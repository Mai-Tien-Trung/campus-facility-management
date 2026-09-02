package com.capstone.campus_facility_management.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Cấu hình thời gian workflow đơn mượn.
 * Hỗ trợ hậu tố Spring Boot: {@code 30s}, {@code 5m}, {@code 24h}, {@code 1d}.
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.borrow")
public class BorrowTimingProperties {

    private Draft draft = new Draft();
    private Request request = new Request();
    private Pickup pickup = new Pickup();
    private Email email = new Email();
    private Extension extension = new Extension();
    private Overdue overdue = new Overdue();
    private Turnover turnover = new Turnover();

    /** Buffer chiếm slot sau expectedReturnDate, tính bằng phút (cho native SQL). */
    public int turnoverBufferMinutes() {
        Duration buffer = turnover.getBufferTime();
        if (buffer == null || buffer.isNegative()) {
            return 0;
        }
        return (int) buffer.toMinutes();
    }

    @Data
    public static class Draft {
        /** Cửa sổ user được sửa/hủy đơn DRAFT. Mặc định: 5 phút. */
        private Duration windowPeriod = Duration.ofMinutes(5);
    }

    @Data
    public static class Request {
        /** Khoảng thời gian tối thiểu giữa ngày mượn và ngày trả. Mặc định: 20 phút. */
        private Duration minBorrowDuration = Duration.ofMinutes(20);
    }

    @Data
    public static class Pickup {
        /** Sau expectedBorrowDate + gracePeriod mà chưa bàn giao → NOT_COLLECTED. Mặc định: 24 giờ. */
        private Duration gracePeriod = Duration.ofHours(24);
        /** Tần suất job quét auto NOT_COLLECTED. Mặc định: 10 giây. */
        private Duration expiryPollInterval = Duration.ofSeconds(10);
    }

    @Data
    public static class Email {
        private Reminder reminder = new Reminder();
    }

    @Data
    public static class Reminder {
        /** Đơn PENDING chờ duyệt quá lâu → nhắc admin. Mặc định: 24 giờ. */
        private Duration pendingPeriod = Duration.ofHours(24);
        /** Nhắc user trước ngày nhận thiết bị. Mặc định: 24 giờ. */
        private Duration pickupBefore = Duration.ofHours(24);
    }

    @Data
    public static class Extension {
        /**
         * User phải gửi yêu cầu gia hạn trước thời điểm trả hiện tại một khoảng tối thiểu
         * (expectedReturnDate − submitBefore). Mặc định: 24 giờ.
         */
        private Duration submitBefore = Duration.ofHours(24);
    }

    @Data
    public static class Overdue {
        /**
         * Nhắc user trước hạn trả bao lâu (approaching deadline reminder).
         * Mặc định: 24 giờ trước expectedReturnDate.
         */
        private Duration reminderBefore = Duration.ofHours(24);

        /** Tần suất poll scheduler kiểm tra đơn quá hạn. Mặc định: 60 giây. */
        private Duration pollInterval = Duration.ofSeconds(60);
    }

    @Data
    public static class Turnover {
        /**
         * Chiếm slot đến expectedReturnDate + bufferTime (nửa khoảng [borrow, return+buffer)).
         * Sửa field này để đổi buffer. Mặc định: 48 giờ.
         */
        private Duration bufferTime = Duration.ofDays(2);
    }
}
