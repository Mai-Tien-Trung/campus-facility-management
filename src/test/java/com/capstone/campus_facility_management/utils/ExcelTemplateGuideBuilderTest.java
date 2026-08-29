package com.capstone.campus_facility_management.utils;

import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ExcelTemplateGuideBuilderTest {

    @Test
    void createsAccentedHighlightedGuideSheetWithUnifiedLayout() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = ExcelTemplateGuideBuilder.createGuideSheet(
                    workbook,
                    "Hướng dẫn sử dụng",
                    new String[][]{{"Quy ước dấu *", "Chỉ cột có dấu * là bắt buộc."}});

            assertEquals("Hướng dẫn", sheet.getSheetName());
            assertFalse(sheet.isDisplayGridlines());
            assertEquals(1, sheet.getNumMergedRegions());
            assertEquals("Hướng dẫn sử dụng", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("Nội dung", sheet.getRow(2).getCell(0).getStringCellValue());
            assertEquals("Hướng dẫn", sheet.getRow(2).getCell(1).getStringCellValue());
            assertEquals(IndexedColors.LIGHT_YELLOW.getIndex(),
                    sheet.getRow(3).getCell(1).getCellStyle().getFillForegroundColor());
        }
    }
}
