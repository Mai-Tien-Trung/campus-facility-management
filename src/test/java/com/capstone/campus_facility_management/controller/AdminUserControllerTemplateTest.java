package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.service.AdminUserService;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class AdminUserControllerTemplateTest {

    @Test
    void downloadTemplateUsesUnifiedRequiredMarkerAndAccentedGuide() throws Exception {
        AdminUserController controller = new AdminUserController(mock(AdminUserService.class));
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.downloadTemplate(response);

        try (XSSFWorkbook workbook = new XSSFWorkbook(
                new ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals("Email * (@fe.edu.vn hoặc @fpt.edu.vn)",
                    workbook.getSheet("Users").getRow(0).getCell(0).getStringCellValue());
            Sheet guide = workbook.getSheet("Hướng dẫn");
            assertEquals("Hướng dẫn import tài khoản giảng viên",
                    guide.getRow(0).getCell(0).getStringCellValue());
            assertEquals(IndexedColors.LIGHT_YELLOW.getIndex(),
                    guide.getRow(3).getCell(1).getCellStyle().getFillForegroundColor());
        }
    }
}
