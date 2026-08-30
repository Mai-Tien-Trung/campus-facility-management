package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.entity.EquipmentBrand;
import com.capstone.campus_facility_management.entity.EquipmentCategory;
import com.capstone.campus_facility_management.repository.EquipmentBrandRepository;
import com.capstone.campus_facility_management.repository.EquipmentCategoryRepository;
import com.capstone.campus_facility_management.service.implement.EquipmentServiceImpl;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EquipmentImportTemplateFormatTest {

    @Test
    void downloadTemplateUsesOnlyAsteriskForRequiredColumnsAndAccentedGuide() throws Exception {
        EquipmentServiceImpl service = mock(EquipmentServiceImpl.class, CALLS_REAL_METHODS);
        EquipmentCategoryRepository categoryRepository = mock(EquipmentCategoryRepository.class);
        EquipmentBrandRepository brandRepository = mock(EquipmentBrandRepository.class);
        when(categoryRepository.findAll()).thenReturn(List.of(
                EquipmentCategory.builder().name("TV và màn hình").build(),
                EquipmentCategory.builder().name("Ghế").build()));
        when(brandRepository.findAll()).thenReturn(List.of(
                EquipmentBrand.builder().name("Samsung").build(),
                EquipmentBrand.builder().name("Sony").build()));
        ReflectionTestUtils.setField(service, "categoryRepository", categoryRepository);
        ReflectionTestUtils.setField(service, "brandRepository", brandRepository);

        byte[] bytes = service.downloadImportTemplate();

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet data = workbook.getSheet("Danh sách thiết bị");
            assertEquals("Tên thiết bị *", data.getRow(0).getCell(0).getStringCellValue());
            assertEquals("Danh mục *", data.getRow(0).getCell(1).getStringCellValue());
            assertEquals("Loại quản lý *", data.getRow(0).getCell(3).getStringCellValue());
            assertEquals("Số lượng nhập *", data.getRow(0).getCell(4).getStringCellValue());
            assertEquals("Ngày bắt đầu BH", data.getRow(0).getCell(5).getStringCellValue());
            assertEquals("Số hợp đồng", data.getRow(0).getCell(8).getStringCellValue());
            assertEquals("Nhập DD/MM/YYYY — để trống = ngày nhập kho",
                    data.getRow(1).getCell(5).getStringCellValue());

            List<? extends DataValidation> validations = data.getDataValidations();
            assertTrue(validations.stream().anyMatch(validation ->
                    "DanhMucDB".equals(validation.getValidationConstraint().getFormula1())));
            assertTrue(validations.stream().anyMatch(validation ->
                    "ThuongHieuDB".equals(validation.getValidationConstraint().getFormula1())));

            Sheet reference = workbook.getSheet("Dữ liệu tham chiếu");
            assertTrue(workbook.isSheetHidden(workbook.getSheetIndex(reference)));
            assertEquals("Ghế", reference.getRow(1).getCell(0).getStringCellValue());
            assertEquals("Samsung", reference.getRow(1).getCell(1).getStringCellValue());

            Sheet guide = workbook.getSheet("Hướng dẫn");
            assertEquals("Hướng dẫn nhập kho thiết bị",
                    guide.getRow(0).getCell(0).getStringCellValue());
            assertEquals(IndexedColors.LIGHT_YELLOW.getIndex(),
                    guide.getRow(3).getCell(1).getCellStyle().getFillForegroundColor());
            assertTrue(guide.getRow(9).getCell(1).getStringCellValue()
                    .contains("không phân biệt chữ hoa/thường"));
        }
    }
}
