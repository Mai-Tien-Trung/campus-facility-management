package com.capstone.campus_facility_management.utils;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;

/**
 * Tạo sheet Hướng dẫn thống nhất cho các file Excel template của hệ thống.
 */
public final class ExcelTemplateGuideBuilder {

    private ExcelTemplateGuideBuilder() {
    }

    public static Sheet createGuideSheet(
            Workbook workbook,
            String title,
            String[][] instructionRows
    ) {
        Sheet sheet = workbook.createSheet("Hướng dẫn");
        sheet.setDisplayGridlines(false);
        sheet.setColumnWidth(0, 7200);
        sheet.setColumnWidth(1, 18000);
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 1));

        CellStyle titleStyle = createTitleStyle(workbook);
        CellStyle headerStyle = createHeaderStyle(workbook);
        CellStyle keyStyle = createGuideCellStyle(workbook, true);
        CellStyle textStyle = createGuideCellStyle(workbook, false);

        Row titleRow = sheet.createRow(0);
        titleRow.setHeightInPoints(30);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue(title);
        titleCell.setCellStyle(titleStyle);

        Row headerRow = sheet.createRow(2);
        headerRow.setHeightInPoints(24);
        setCell(headerRow, 0, "Nội dung", headerStyle);
        setCell(headerRow, 1, "Hướng dẫn", headerStyle);

        for (int i = 0; i < instructionRows.length; i++) {
            Row row = sheet.createRow(i + 3);
            int contentLength = instructionRows[i][1] == null ? 0 : instructionRows[i][1].length();
            row.setHeightInPoints(contentLength > 100 ? 54 : 42);
            setCell(row, 0, instructionRows[i][0], keyStyle);
            setCell(row, 1, instructionRows[i][1], textStyle);
        }

        sheet.createFreezePane(0, 3);
        return sheet;
    }

    private static CellStyle createTitleStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 14);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.LEFT);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        setBorders(style);
        return style;
    }

    private static CellStyle createHeaderStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        setBorders(style);
        return style;
    }

    private static CellStyle createGuideCellStyle(Workbook workbook, boolean keyCell) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(keyCell);
        font.setColor(IndexedColors.DARK_TEAL.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setVerticalAlignment(VerticalAlignment.TOP);
        style.setWrapText(true);
        setBorders(style);
        return style;
    }

    private static void setCell(Row row, int column, String value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(value == null ? "" : value);
        cell.setCellStyle(style);
    }

    private static void setBorders(CellStyle style) {
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }
}
