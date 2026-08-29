import { FileBlob, SpreadsheetFile } from "@oai/artifact-tool";

const files = [
  "C:/Users/Admin/Downloads/Template_Scan_Kiem_ke_dinh_ki_29_08_2026.xlsx",
  "C:/Users/Admin/Downloads/mau_nhap_kho_thiet_bi (6).xlsx",
  "C:/Users/Admin/Downloads/import_users_template (3).xlsx",
];

for (const file of files) {
  const input = await FileBlob.load(file);
  const workbook = await SpreadsheetFile.importXlsx(input);
  const summary = await workbook.inspect({
    kind: "workbook,sheet,table,region",
    maxChars: 10000,
    tableMaxRows: 12,
    tableMaxCols: 15,
    tableMaxCellChars: 120,
  });
  console.log(`\n===== ${file} =====`);
  console.log(summary.ndjson);
}
