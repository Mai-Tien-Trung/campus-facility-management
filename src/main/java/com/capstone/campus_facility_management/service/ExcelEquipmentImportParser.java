package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.ParsedEquipmentImportRow;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ExcelEquipmentImportParser {
    List<ParsedEquipmentImportRow> parse(MultipartFile file);
}
