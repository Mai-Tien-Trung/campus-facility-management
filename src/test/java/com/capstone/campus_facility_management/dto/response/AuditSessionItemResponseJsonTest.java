package com.capstone.campus_facility_management.dto.response;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuditSessionItemResponseJsonTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void serializesAutoConfirmedWithFrontendContractName() throws Exception {
        AuditSessionItemResponse response = AuditSessionItemResponse.builder()
                .isAutoConfirmed(true)
                .build();

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsBytes(response));

        assertTrue(json.get("isAutoConfirmed").asBoolean());
        assertFalse(json.has("autoConfirmed"));
    }
}
