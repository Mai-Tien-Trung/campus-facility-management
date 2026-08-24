package com.capstone.campus_facility_management.service.implement.repair;

import com.capstone.campus_facility_management.repository.RepairTicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class RepairTicketCodeGenerator {

    private static final DateTimeFormatter CODE_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final char[] CODE_ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RepairTicketRepository repairTicketRepository;

    public String generateUniqueCode() {
        for (int attempt = 0; attempt < 3; attempt++) {
            String code = "RP-"
                    + ZonedDateTime.now(ZoneOffset.UTC).format(CODE_TIME)
                    + "-"
                    + randomSuffix(4);
            if (!repairTicketRepository.existsByTicketCode(code)) {
                return code;
            }
        }
        return "RP-"
                + ZonedDateTime.now(ZoneOffset.UTC).format(CODE_TIME)
                + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private static String randomSuffix(int length) {
        char[] buf = new char[length];
        for (int i = 0; i < length; i++) {
            buf[i] = CODE_ALPHABET[RANDOM.nextInt(CODE_ALPHABET.length)];
        }
        return new String(buf);
    }
}
