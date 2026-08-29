package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.service.implement.EquipmentServiceImpl;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

class EquipmentImportTemplateFormatTest {

    @Test
    void downloadTemplateUsesOnlyAsteriskForRequiredColumnsAndAccentedGuide() throws Exception {
        EquipmentServiceImpl service = mock(EquipmentServiceImpl.class, CALLS_REAL_METHODS);

        byte[] bytes = service.downloadImportTemplate();

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet data = workbook.getSheet("Danh sách thiết bị");
            assertEquals("Tên thiết bị *", data.getRow(0).getCell(0).getStringCellValue());
            assertEquals("Danh mục *", data.getRow(0).getCell(1).getStringCellValue());
            assertEquals("Loại quản lý *", data.getRow(0).getCell(3).getStringCellValue());
            assertEquals("Số lượng nhập *", data.getRow(0).getCell(4).getStringCellValue());
            assertEquals("Ngày bắt đầu BH", data.getRow(0).getCell(5).getStringCellValue());
            assertEquals("Số hợp đồng", data.getRow(0).getCell(8).getStringCellValue());

            Sheet guide = workbook.getSheet("Hướng dẫn");
            assertEquals("Hướng dẫn nhập kho thiết bị",
                    guide.getRow(0).getCell(0).getStringCellValue());
            assertEquals(IndexedColors.LIGHT_YELLOW.getIndex(),
                    guide.getRow(3).getCell(1).getCellStyle().getFillForegroundColor());
        }
    }
}
