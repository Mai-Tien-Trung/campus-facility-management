import fs from "node:fs/promises";
import path from "node:path";
import { FileBlob, SpreadsheetFile } from "@oai/artifact-tool";

const outputDir = "D:/campus-facility-management/.codex-tmp/template-format-audit/renders";
await fs.mkdir(outputDir, { recursive: true });

const workbooks = [
  {
    key: "audit",
    file: "C:/Users/Admin/Downloads/Template_Scan_Kiem_ke_dinh_ki_29_08_2026.xlsx",
    sheets: ["Scan input", "Expected serials", "Hướng dẫn"],
  },
  {
    key: "equipment",
    file: "C:/Users/Admin/Downloads/mau_nhap_kho_thiet_bi (6).xlsx",
    sheets: ["Danh sach thiet bi", "Huong dan"],
  },
  {
    key: "users",
    file: "C:/Users/Admin/Downloads/import_users_template (3).xlsx",
    sheets: ["Users", "Huong dan"],
  },
];

for (const spec of workbooks) {
  const workbook = await SpreadsheetFile.importXlsx(await FileBlob.load(spec.file));
  for (const sheetName of spec.sheets) {
    const image = await workbook.render({ sheetName, autoCrop: "all", scale: 1.5, format: "png" });
    const safeName = sheetName.normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[^a-zA-Z0-9]+/g, "_");
    const fileName = `${spec.key}_${safeName}.png`;
    await fs.writeFile(path.join(outputDir, fileName), new Uint8Array(await image.arrayBuffer()));
    console.log(path.join(outputDir, fileName));
  }
}
