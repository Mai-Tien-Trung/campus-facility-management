package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.dto.request.ParsedEquipmentImportRow;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.service.ExcelEquipmentImportParser;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class ExcelEquipmentImportParserImpl implements ExcelEquipmentImportParser {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Override
    public List<ParsedEquipmentImportRow> parse(MultipartFile file) {
        validateFile(file);
        try (InputStream input = file.getInputStream(); Workbook workbook = new XSSFWorkbook(input)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BadRequestException("Excel file does not contain a worksheet.");
            }
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            DataFormatter formatter = new DataFormatter(Locale.forLanguageTag("vi-VN"));
            Sheet sheet = workbook.getSheetAt(0);
            List<ParsedEquipmentImportRow> rows = new ArrayList<>();

            for (int index = 2; index <= sheet.getLastRowNum(); index++) {
                Row row = sheet.getRow(index);
                if (row == null || isDataRowBlank(row, formatter, evaluator)) {
                    continue;
                }
                String equipmentName = text(row, 0, formatter, evaluator);
                if (equipmentName != null && equipmentName.startsWith("[MẪU]")) {
                    continue;
                }
                rows.add(parseRow(row, index + 1, formatter, evaluator));
            }
            return rows;
        } catch (BadRequestException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw new BadRequestException("Cannot read the .xlsx file: " + exception.getMessage());
        }
    }

    private ParsedEquipmentImportRow parseRow(
            Row row, int rowNumber, DataFormatter formatter, FormulaEvaluator evaluator) {
        String name = text(row, 0, formatter, evaluator);
        String category = text(row, 1, formatter, evaluator);
        String brand = text(row, 2, formatter, evaluator);
        String managementValue = text(row, 3, formatter, evaluator);
        String quantityValue = text(row, 4, formatter, evaluator);
        String duration = text(row, 6, formatter, evaluator);

        ManagementType managementType = parseManagementType(managementValue);
        Integer quantity = parsePositiveInteger(quantityValue);
        OffsetDateTime warrantyStartedAt = date(row.getCell(5), evaluator);
        OffsetDateTime warrantyExpiresAt = date(row.getCell(7), evaluator);
        String validationError = validate(name, category, managementValue, managementType, quantityValue, quantity);

        if (warrantyExpiresAt == null && duration != null) {
            int months = warrantyMonths(duration);
            if (months < 0) {
                validationError = appendError(validationError, "Warranty duration is invalid");
            } else {
                OffsetDateTime start = warrantyStartedAt != null
                        ? warrantyStartedAt
                        : LocalDate.now(ZONE).atStartOfDay(ZONE).toOffsetDateTime();
                warrantyExpiresAt = start.plusMonths(months);
            }
        }

        return ParsedEquipmentImportRow.builder()
                .rowNumber(rowNumber)
                .equipmentName(name)
                .categoryName(category)
                .brandName(brand)
                .managementType(managementType)
                .quantity(quantity)
                .warrantyStartedAt(warrantyStartedAt)
                .warrantyExpiresAt(warrantyExpiresAt)
                .contractNumber(text(row, 8, formatter, evaluator))
                .supplier(text(row, 9, formatter, evaluator))
                .note(text(row, 10, formatter, evaluator))
                .description(text(row, 11, formatter, evaluator))
                .validationError(validationError)
                .build();
    }

    private void validateFile(MultipartFile file) {
        String filename = file == null ? null : file.getOriginalFilename();
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Excel file is required.");
        }
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new BadRequestException("Only .xlsx files are supported.");
        }
    }

    private String validate(
            String name,
            String category,
            String managementValue,
            ManagementType managementType,
            String quantityValue,
            Integer quantity) {
        String error = null;
        if (name == null) error = appendError(error, "Equipment name is required");
        if (name != null && name.length() > 150) error = appendError(error, "Equipment name exceeds 150 characters");
        if (category == null) error = appendError(error, "Category is required");
        if (managementValue == null || managementType == null) {
            error = appendError(error, "Management type must be BY_SERIAL or BY_QUANTITY");
        }
        if (quantityValue == null || quantity == null) {
            error = appendError(error, "Quantity must be a positive integer");
        }
        return error;
    }

    private String appendError(String current, String next) {
        return current == null ? next : current + "; " + next;
    }

    private boolean isDataRowBlank(Row row, DataFormatter formatter, FormulaEvaluator evaluator) {
        for (int column = 0; column <= 4; column++) {
            if (text(row, column, formatter, evaluator) != null) return false;
        }
        return true;
    }

    private String text(Row row, int column, DataFormatter formatter, FormulaEvaluator evaluator) {
        Cell cell = row.getCell(column);
        if (cell == null) return null;
        String value;
        try {
            value = formatter.formatCellValue(cell, evaluator);
        } catch (RuntimeException exception) {
            value = formatter.formatCellValue(cell);
        }
        value = value == null ? null : value.trim();
        return value == null || value.isEmpty() ? null : value;
    }

    private ManagementType parseManagementType(String value) {
        if (value == null) return null;
        try {
            return ManagementType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private Integer parsePositiveInteger(String value) {
        if (value == null) return null;
        try {
            double number = Double.parseDouble(value.replace(',', '.'));
            if (number < 1 || number != Math.rint(number) || number > Integer.MAX_VALUE) return null;
            return (int) number;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private OffsetDateTime date(Cell cell, FormulaEvaluator evaluator) {
        if (cell == null) return null;
        try {
            CellValue value = cell.getCellType() == CellType.FORMULA ? evaluator.evaluate(cell) : null;
            if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                return cell.getLocalDateTimeCellValue().atZone(ZONE).toOffsetDateTime();
            }
            if (value != null && value.getCellType() == CellType.NUMERIC && value.getNumberValue() > 0) {
                LocalDate localDate = DateUtil.getLocalDateTime(value.getNumberValue()).toLocalDate();
                return localDate.atStartOfDay(ZONE).toOffsetDateTime();
            }
        } catch (RuntimeException ignored) {
            // Formula cells without a cached result fall back to the duration column.
        }
        return null;
    }

    private int warrantyMonths(String value) {
        String normalized = value.toLowerCase(Locale.ROOT).trim();
        return switch (normalized) {
            case "1 tháng", "1 thang" -> 1;
            case "3 tháng", "3 thang" -> 3;
            case "6 tháng", "6 thang" -> 6;
            case "12 tháng", "12 thang", "1 năm", "1 nam" -> 12;
            case "2 năm", "2 nam" -> 24;
            case "3 năm", "3 nam" -> 36;
            default -> -1;
        };
    }
}
