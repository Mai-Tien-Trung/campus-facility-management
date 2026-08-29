import fs from "node:fs/promises";
import path from "node:path";
import { FileBlob, SpreadsheetFile } from "@oai/artifact-tool";

const outputDir = "D:/campus-facility-management/outputs/template-format-standardized";
const renderDir = `${outputDir}/renders`;
await fs.mkdir(renderDir, { recursive: true });

const colors = { darkBlue: "#0B3A66", darkTeal: "#0F4C5C", paleYellow: "#FFF7CC", border: "#D7C66A", white: "#FFFFFF" };

function styleRequiredHeader(range) {
  range.format = {
    fill: colors.darkBlue,
    font: { bold: true, color: colors.white },
    horizontalAlignment: "center",
    verticalAlignment: "center",
    wrapText: true,
    borders: { preset: "all", style: "thin", color: "#94A3B8" },
  };
}

function buildGuide(sheet, title, rows) {
  sheet.getRange("A1:B20").clear({ applyTo: "all" });
  sheet.mergeCells("A1:B1");
  sheet.showGridLines = false;
  sheet.getRange("A1").values = [[title]];
  sheet.getRange("A1:B1").format = {
    fill: colors.darkTeal,
    font: { bold: true, color: colors.white, size: 14 },
    verticalAlignment: "center",
    borders: { preset: "all", style: "thin", color: colors.darkTeal },
  };
  sheet.getRange("A1:B1").format.rowHeight = 30;
  sheet.getRange("A3:B3").values = [["Nội dung", "Hướng dẫn"]];
  styleRequiredHeader(sheet.getRange("A3:B3"));
  sheet.getRange(`A4:B${rows.length + 3}`).values = rows;
  sheet.getRange(`A4:B${rows.length + 3}`).format = {
    fill: colors.paleYellow,
    font: { color: colors.darkTeal },
    verticalAlignment: "top",
    wrapText: true,
    borders: { preset: "all", style: "thin", color: colors.border },
  };
  sheet.getRange(`A4:A${rows.length + 3}`).format.font = { bold: true, color: colors.darkTeal };
  sheet.getRange("A:A").format.columnWidth = 28;
  sheet.getRange("B:B").format.columnWidth = 72;
  sheet.getRange(`A4:B${rows.length + 3}`).format.rowHeight = 42;
  sheet.freezePanes.freezeRows(3);
}

async function load(file) {
  return SpreadsheetFile.importXlsx(await FileBlob.load(file));
}

async function saveAndVerify(workbook, outputName, renders) {
  const formulaErrors = await workbook.inspect({
    kind: "match",
    searchTerm: "#REF!|#DIV/0!|#VALUE!|#NAME\\?|#N/A",
    options: { useRegex: true, maxResults: 100 },
    summary: `formula error scan for ${outputName}`,
  });
  console.log(`ERROR_SCAN ${outputName}\n${formulaErrors.ndjson}`);
  for (const spec of renders) {
    const image = await workbook.render({ sheetName: spec.sheet, range: spec.range, scale: 1.5, format: "png" });
    await fs.writeFile(path.join(renderDir, `${outputName.replace(/\.xlsx$/, "")}_${spec.key}.png`), new Uint8Array(await image.arrayBuffer()));
  }
  const output = await SpreadsheetFile.exportXlsx(workbook);
  await output.save(path.join(outputDir, outputName));
}

const equipment = await load("C:/Users/Admin/Downloads/mau_nhap_kho_thiet_bi (6).xlsx");
const equipmentData = equipment.worksheets.getItem("Danh sach thiet bi");
equipmentData.getRange("A1:L1").values = [[
  "Tên thiết bị *", "Danh mục *", "Thương hiệu", "Loại quản lý *", "Số lượng nhập *",
  "Ngày bắt đầu BH", "Thời hạn bảo hành", "Ngày hết BH", "Số hợp đồng", "Nhà cung cấp", "Ghi chú lô", "Mô tả thiết bị",
]];
styleRequiredHeader(equipmentData.getRange("A1:L1"));
for (const cell of ["C4", "G4", "I4", "J4", "L4"]) {
  equipmentData.getRange(cell).values = [[""]];
}
const equipmentGuide = equipment.worksheets.getItem("Huong dan");
buildGuide(equipmentGuide, "Hướng dẫn nhập kho thiết bị", [
  ["Quy ước dấu *", "Chỉ các cột có dấu * mới bắt buộc phải điền."],
  ["Sheet dữ liệu", "Nhập dữ liệu tại sheet 'Danh sách thiết bị'. Không đổi tên sheet và không xoá dòng tiêu đề."],
  ["Dòng bắt đầu nhập", "Nhập từ dòng 3 trở đi. Dòng 1 là tiêu đề, dòng 2 là ghi chú nhanh theo từng cột."],
  ["Cột bắt buộc", "Tên thiết bị, Danh mục, Loại quản lý và Số lượng nhập là bắt buộc."],
  ["Loại quản lý", "BY_SERIAL: hệ thống sinh từng mã SKU riêng cho mỗi thiết bị. BY_QUANTITY: quản lý theo số lượng tổng của lô hàng."],
  ["Danh mục / Thương hiệu", "Danh mục phải trùng tên trong hệ thống. Thương hiệu có thể để trống; nếu không tìm thấy thì bỏ qua."],
  ["Bảo hành", "Ngày bắt đầu bảo hành dùng định dạng DD/MM/YYYY. Thời hạn bảo hành chọn trong danh sách. Ngày hết bảo hành được tự tính và có thể gõ đè nếu cần."],
  ["Số hợp đồng / Nhà cung cấp", "Các cột này không bắt buộc, dùng để lưu thông tin mua sắm và bảo hành của lô nhập."],
  ["Mô tả thiết bị", "Chỉ dùng khi tạo thiết bị mới. Nếu thiết bị đã tồn tại, mô tả hiện có sẽ được giữ nguyên."],
  ["Kiểm tra trước khi import", "Không để dòng trống xen giữa danh sách. Kiểm tra Số lượng nhập phải là số nguyên dương."],
]);
await saveAndVerify(equipment, "mau_nhap_kho_thiet_bi_chuan_hoa.xlsx", [
  { sheet: "Danh sach thiet bi", range: "A1:L12", key: "du_lieu" },
  { sheet: "Huong dan", range: "A1:B13", key: "huong_dan" },
]);

const users = await load("C:/Users/Admin/Downloads/import_users_template (3).xlsx");
const usersData = users.worksheets.getItem("Users");
usersData.getRange("A1").values = [["Email * (@fe.edu.vn hoặc @fpt.edu.vn)"]];
styleRequiredHeader(usersData.getRange("A1"));
usersData.getRange("A:A").format.columnWidth = 42;
const usersGuide = users.worksheets.getItem("Huong dan");
buildGuide(usersGuide, "Hướng dẫn import tài khoản giảng viên", [
  ["Quy ước dấu *", "Chỉ các cột có dấu * mới bắt buộc phải điền."],
  ["Dữ liệu cần nhập", "Nhập email giảng viên vào cột A của sheet Users."],
  ["Mỗi dòng", "Mỗi dòng tương ứng với một tài khoản."],
  ["Domain hợp lệ", "Chỉ chấp nhận @fe.edu.vn hoặc @fpt.edu.vn."],
  ["Cấu trúc file", "Không đổi tên sheet Users và không xoá dòng tiêu đề."],
  ["Sau khi import", "Tài khoản mới tạo sẽ cần giảng viên thiết lập lần đầu sau khi đăng nhập."],
]);
await saveAndVerify(users, "import_users_template_chuan_hoa.xlsx", [
  { sheet: "Users", range: "A1:A6", key: "users" },
  { sheet: "Huong dan", range: "A1:B9", key: "huong_dan" },
]);

const audit = await load("C:/Users/Admin/Downloads/Template_Scan_Kiem_ke_dinh_ki_29_08_2026.xlsx");
const auditInput = audit.worksheets.getItem("Scan input");
auditInput.getRange("A1").values = [["Mã đã quét *"]];
styleRequiredHeader(auditInput.getRange("A1:B1"));
auditInput.getRange("A1:B1").format.wrapText = false;
auditInput.getRange("A:A").format.columnWidth = 22;
audit.worksheets.getItem("Expected serials").getRange("F7:K24").values =
  Array.from({ length: 18 }, () => Array(6).fill(""));
const auditGuide = audit.worksheets.getItem("Hướng dẫn");
buildGuide(auditGuide, "Hướng dẫn sử dụng template kiểm kê", [
  ["Quy ước dấu *", "Chỉ cột Mã đã quét * bắt buộc khi nhập dữ liệu scan."],
  ["Bước 1", "Mở sheet Scan input."],
  ["Bước 2", "Đặt con trỏ vào ô A2."],
  ["Bước 3", "Scan liên tục mã SKU BY_SERIAL hoặc mã tem lô BY_QUANTITY vào cột Mã đã quét *."],
  ["Bước 4", "Không sửa các sheet Expected serials / Reference labels."],
  ["Thiết bị đang mượn", "Trong Expected serials, SKU BORROWED không cần scan tại kho; các cột đơn mượn cho biết người đang giữ và hạn trả."],
  ["Lưu ý trạng thái", "BORROWED_OUTSIDE_WAREHOUSE chỉ giải thích thiết bị vắng mặt theo đơn mượn, không phải xác nhận kiểm tra vật lý thiết bị."],
  ["Thiết bị theo số lượng", "Với BY_QUANTITY, mã tem lô dùng để đếm và tham khảo lô; kết luận chính thức theo tổng số lượng thiết bị trong kho."],
  ["Hoàn tất", "Lưu file và import lại vào hệ thống."],
]);
await saveAndVerify(audit, "Template_Scan_Kiem_ke_dinh_ki_29_08_2026_chuan_hoa.xlsx", [
  { sheet: "Scan input", range: "A1:B8", key: "scan_input" },
  { sheet: "Expected serials", range: "A1:K10", key: "expected_serials" },
  { sheet: "Hướng dẫn", range: "A1:B12", key: "huong_dan" },
]);

console.log(`OUTPUT_DIR ${outputDir}`);
