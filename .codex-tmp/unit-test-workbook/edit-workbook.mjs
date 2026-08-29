import fs from "node:fs/promises";
import path from "node:path";
import { FileBlob, SpreadsheetFile } from "@oai/artifact-tool";

const inputPath = "C:/Users/Admin/Downloads/Report5_Unit Test (1).xlsx";
const outputDir = "D:/campus-facility-management/outputs/unit-test-five-functions";
const previewDir = path.join(outputDir, "previews");
const outputPath = path.join(outputDir, "Report5_Unit_Test_with_5_functions.xlsx");

const CREATED_BY = "Mai Tiến Trung";
const EXECUTED_BY = "";

const functionDefinitions = [
  {
    no: 29,
    requirementName: "Update Equipment Catalog",
    className: "EquipmentServiceImpl",
    functionName: "updateEquipment",
    sheetName: "updateEquipment",
    description: "Update selected equipment fields and enforce management-type restrictions.",
    precondition: "Admin is authenticated; equipment exists for successful cases; referenced category and brand are valid.",
    lineCount: 33,
    testRequirement: "Verify partial equipment updates, management type changes, missing master data, and image URL normalization.",
    conditions: {
      11: ["D", "Can connect with server"],
      12: ["D", "Authenticated as an ADMIN user"],
      13: ["B", "Equipment ID"],
      14: ["D", "Equipment ID exists and is active"],
      15: ["D", "Equipment ID does not exist"],
      16: ["B", "Update Fields"],
      17: ["D", "Valid partial update for name and description"],
      18: ["D", "Change management type when equipment has no SKU"],
      19: ["D", "Change management type when equipment already has SKUs"],
      20: ["D", "Category ID does not exist"],
      21: ["D", "Image URL contains only blank characters"],
      22: ["B", "Existing Inventory State"],
      23: ["D", "No SKU exists for the equipment"],
      24: ["D", "At least one SKU exists for the equipment"],
      25: ["B", "Expected Persistence"],
      26: ["D", "Save updated equipment"],
      27: ["D", "Keep fields omitted from the request unchanged"],
      28: ["B", "Input Normalization"],
      29: ["D", "Trim equipment name before saving"],
      30: ["D", "Normalize blank image URL to null"],
    },
    confirmations: {
      33: "EquipmentResponse contains the updated fields",
      34: "Fields omitted from the request remain unchanged",
      35: "Management type is updated when no SKU exists",
      36: "Blank image URL is stored as null",
      37: "Exception",
      38: "ResourceNotFoundException",
      39: "ConflictException",
      40: "Log message",
      41: "Updated equipment [equipmentId]: equipmentName",
    },
    testCases: [
      { type: "N", rows: [11, 12, 14, 17, 26, 27, 29, 33, 34, 41] },
      { type: "N", rows: [11, 12, 14, 18, 23, 26, 35, 41] },
      { type: "A", rows: [11, 12, 14, 19, 24, 37, 39] },
      { type: "A", rows: [11, 12, 14, 20, 37, 38] },
      { type: "B", rows: [11, 12, 14, 21, 26, 30, 33, 36, 41] },
    ],
  },
  {
    no: 30,
    requirementName: "SKU Status Management",
    className: "EquipmentServiceImpl",
    functionName: "updateSkuStatus",
    sheetName: "updateSkuStatus",
    description: "Apply an allowed warehouse SKU status transition and update available quantity and status history.",
    precondition: "Admin is authenticated; SKU belongs to active equipment; requested transition follows the warehouse transition matrix.",
    lineCount: 50,
    testRequirement: "Verify allowed and prohibited SKU transitions, inventory quantity deltas, missing SKU handling, and status log creation.",
    conditions: {
      11: ["D", "Can connect with server"],
      12: ["D", "Authenticated as an ADMIN user"],
      13: ["B", "SKU Record"],
      14: ["D", "SKU exists and belongs to active equipment"],
      15: ["D", "SKU does not exist or equipment was deleted"],
      16: ["B", "Current Status"],
      17: ["D", "AVAILABLE"],
      18: ["D", "MAINTENANCE"],
      19: ["D", "BORROWED"],
      20: ["B", "Target Status"],
      21: ["D", "MAINTENANCE"],
      22: ["D", "AVAILABLE"],
      23: ["D", "RESERVED"],
      24: ["B", "Inventory State"],
      25: ["D", "Equipment row can be locked for quantity update"],
      26: ["D", "availableQuantity is greater than zero"],
      27: ["B", "Status Change Metadata"],
      28: ["D", "Admin note is provided"],
      29: ["D", "Admin note is omitted"],
    },
    confirmations: {
      33: "EquipmentSkuResponse contains the target status",
      34: "availableQuantity decreases by 1 when leaving AVAILABLE",
      35: "availableQuantity increases by 1 when returning to AVAILABLE",
      36: "EquipmentSkuLog status history is created",
      37: "Exception",
      38: "ResourceNotFoundException",
      39: "IllegalArgumentException for invalid transition",
      40: "Log message",
      41: "SKU [skuCode]: fromStatus -> toStatus",
    },
    testCases: [
      { type: "N", rows: [11, 12, 14, 17, 21, 25, 26, 28, 33, 34, 36, 41] },
      { type: "N", rows: [11, 12, 14, 18, 22, 25, 29, 33, 35, 36, 41] },
      { type: "A", rows: [11, 12, 14, 19, 21, 37, 39] },
      { type: "A", rows: [11, 12, 14, 17, 23, 37, 39] },
      { type: "A", rows: [11, 12, 15, 37, 38] },
    ],
  },
  {
    no: 31,
    requirementName: "Create Audit Session",
    className: "AuditSessionServiceImpl",
    functionName: "createSession",
    sheetName: "createSession",
    description: "Create an IN_PROGRESS audit session and pre-populate snapshot items according to the selected scope.",
    precondition: "Admin is authenticated; no other audit session is IN_PROGRESS; eligible inventory exists in the selected scope.",
    lineCount: 45,
    testRequirement: "Verify session creation for supported scopes, open-session protection, equipment selection, and snapshot item generation.",
    conditions: {
      11: ["D", "Can connect with server"],
      12: ["D", "Authenticated as an ADMIN user"],
      13: ["B", "Current Audit State"],
      14: ["D", "No audit session is currently IN_PROGRESS"],
      15: ["D", "Another audit session is already IN_PROGRESS"],
      16: ["B", "Requested Scope"],
      17: ["D", "ALL"],
      18: ["D", "BY_SERIAL"],
      19: ["B", "Eligible Equipment"],
      20: ["D", "Mixed BY_SERIAL and BY_QUANTITY equipment exists"],
      21: ["D", "Serial-managed equipment and eligible SKUs exist"],
      22: ["D", "No equipment matches the selected scope"],
      23: ["D", "Equipment matches scope but has no inventory item to audit"],
      24: ["B", "Request Data"],
      25: ["D", "Valid session name and optional notes"],
      26: ["D", "Current admin user ID is available"],
      27: ["B", "Snapshot Generation"],
      28: ["D", "Create quantity snapshot items"],
      29: ["D", "Create one serial audit item per eligible SKU"],
      30: ["D", "Auto-confirm BORROWED and RESERVED SKUs"],
    },
    confirmations: {
      33: "AuditSessionResponse has status IN_PROGRESS",
      34: "Audit session is saved with creator and selected scope",
      35: "AuditSessionItem records are saved",
      36: "Generated items match the selected scope",
      37: "Exception",
      38: "ConflictException when another session is open",
      39: "BadRequestException when no auditable inventory exists",
      40: "Log message",
      41: "Created audit session with scope and total item count",
    },
    testCases: [
      { type: "N", rows: [11, 12, 14, 17, 20, 25, 26, 28, 29, 30, 33, 34, 35, 36, 41] },
      { type: "N", rows: [11, 12, 14, 18, 21, 25, 26, 29, 30, 33, 34, 35, 36, 41] },
      { type: "A", rows: [11, 12, 15, 25, 37, 38] },
      { type: "A", rows: [11, 12, 14, 18, 22, 25, 26, 37, 39] },
      { type: "B", rows: [11, 12, 14, 18, 23, 25, 26, 37, 39] },
    ],
  },
  {
    no: 32,
    requirementName: "Audit SKU Scan",
    className: "AuditSessionServiceImpl",
    functionName: "scanSku",
    sheetName: "scanSku",
    description: "Record a physical SKU scan for an IN_PROGRESS audit session and preserve auto-confirmed borrowed or reserved items.",
    precondition: "Admin is authenticated; audit session is IN_PROGRESS; SKU belongs to the audit session.",
    lineCount: 20,
    testRequirement: "Verify valid SKU scanning, auto-confirmed item handling, session status guards, and unknown SKU rejection.",
    conditions: {
      11: ["D", "Can connect with server"],
      12: ["D", "Authenticated as an ADMIN user"],
      13: ["B", "Audit Session"],
      14: ["D", "Audit session exists with status IN_PROGRESS"],
      15: ["D", "Audit session does not exist"],
      16: ["D", "Audit session status is COMPLETED or CANCELLED"],
      17: ["B", "SKU Membership"],
      18: ["D", "AVAILABLE SKU belongs to the audit session"],
      19: ["D", "BORROWED or RESERVED SKU is auto-confirmed"],
      20: ["D", "SKU code does not belong to the audit session"],
      21: ["B", "Initial Audit Item State"],
      22: ["D", "isFound is false"],
      23: ["D", "isAutoConfirmed is true"],
      24: ["B", "Request Data"],
      25: ["D", "SKU code is provided"],
      26: ["B", "Persistence"],
      27: ["D", "Save isFound=true for a physical warehouse item"],
      28: ["D", "Do not rewrite an auto-confirmed item"],
    },
    confirmations: {
      33: "AuditSessionItemResponse has isFound=true",
      34: "Response reports alreadyConfirmed=true for auto-confirmed SKU",
      35: "Audit item is saved for a valid warehouse scan",
      36: "Auto-confirmed item remains unchanged",
      37: "Exception",
      38: "ResourceNotFoundException",
      39: "BadRequestException when session is not IN_PROGRESS",
      40: "Log message",
      41: "Scan SKU skuCode - is_found=true or auto-confirmed",
    },
    testCases: [
      { type: "N", rows: [11, 12, 14, 18, 22, 25, 27, 33, 35, 41] },
      { type: "N", rows: [11, 12, 14, 19, 23, 25, 28, 34, 36, 41] },
      { type: "A", rows: [11, 12, 15, 25, 37, 38] },
      { type: "A", rows: [11, 12, 16, 25, 37, 39] },
      { type: "A", rows: [11, 12, 14, 20, 25, 37, 38] },
    ],
  },
  {
    no: 33,
    requirementName: "Audit Quantity Update",
    className: "AuditSessionServiceImpl",
    functionName: "updateItemQuantity",
    sheetName: "updateItemQuantity",
    description: "Record the physically counted quantity for a BY_QUANTITY audit item in an IN_PROGRESS session.",
    precondition: "Admin is authenticated; audit session is IN_PROGRESS; audit item belongs to the session and is BY_QUANTITY.",
    lineCount: 21,
    testRequirement: "Verify normal and zero counted quantities, missing items, cross-session protection, and BY_SERIAL rejection.",
    conditions: {
      11: ["D", "Can connect with server"],
      12: ["D", "Authenticated as an ADMIN user"],
      13: ["B", "Audit Session"],
      14: ["D", "Audit session exists with status IN_PROGRESS"],
      15: ["B", "Audit Item"],
      16: ["D", "BY_QUANTITY item belongs to the audit session"],
      17: ["D", "Audit item does not exist"],
      18: ["D", "Audit item belongs to another audit session"],
      19: ["D", "Audit item represents a BY_SERIAL SKU"],
      20: ["B", "Counted Quantity"],
      21: ["D", "Normal counted quantity: 10"],
      22: ["D", "Boundary counted quantity: 0"],
      23: ["B", "Request Identifiers"],
      24: ["D", "Valid session ID"],
      25: ["D", "Valid item ID"],
      26: ["D", "Unknown item ID"],
      27: ["B", "Persistence"],
      28: ["D", "Save countedQuantity on the audit item"],
    },
    confirmations: {
      33: "AuditSessionItemResponse contains the counted quantity",
      34: "Audit item is saved with the new countedQuantity",
      35: "Zero counted quantity is accepted",
      36: "No inventory quantity is changed before completing the audit",
      37: "Exception",
      38: "ResourceNotFoundException",
      39: "BadRequestException for wrong session or BY_SERIAL item",
      40: "Log message",
      41: "Update quantity: itemId and countedQuantity",
    },
    testCases: [
      { type: "N", rows: [11, 12, 14, 16, 21, 24, 25, 28, 33, 34, 36, 41] },
      { type: "B", rows: [11, 12, 14, 16, 22, 24, 25, 28, 33, 34, 35, 36, 41] },
      { type: "A", rows: [11, 12, 14, 17, 24, 26, 37, 38] },
      { type: "A", rows: [11, 12, 14, 18, 24, 25, 37, 39] },
      { type: "A", rows: [11, 12, 14, 19, 24, 25, 37, 39] },
    ],
  },
];

function writeCell(sheet, address, value) {
  sheet.getRange(address).values = [[value]];
}

function setColumnWidths(sheet) {
  const widths = {
    A: 11,
    B: 24,
    C: 6,
    D: 48,
    E: 3,
    F: 10,
    G: 10,
    H: 10,
    I: 10,
    J: 10,
    K: 3,
    L: 10,
    M: 10,
    N: 10,
    O: 18,
  };
  for (const [column, width] of Object.entries(widths)) {
    sheet.getRange(`${column}1:${column}46`).format.columnWidth = width;
  }
}

function createFunctionSheet(workbook, template, definition, functionsRow) {
  const sheet = workbook.worksheets.add(definition.sheetName);
  sheet.getRange("A1:O46").copyFrom(template.getRange("A1:O46"), "all");
  sheet.getRange("A1:O46").clear({ applyTo: "contents" });

  const merges = [
    "A2:B2", "C2:D2", "F2:K2", "L2:O2",
    "A3:B3", "C3:D3", "F3:K3", "L3:O3",
    "A4:B4", "C4:D4", "F4:K4", "L4:O4",
    "A5:B5", "C5:O5",
    "A6:B6", "C6:D6", "F6:K6", "L6:N6",
    "A7:B7", "C7:D7", "F7:K7",
    "A10:A31", "A32:A41", "A43:A46",
    "B10:D10", "B32:D32", "B43:D43", "B44:D44", "B45:D45", "B46:D46",
  ];
  for (const merge of merges) {
    sheet.mergeCells(merge);
  }

  setColumnWidths(sheet);
  sheet.getRange("A1:O46").format.wrapText = true;
  sheet.getRange("A1:O46").format.verticalAlignment = "center";

  writeCell(sheet, "A2", "Function Code");
  sheet.getRange("C2").formulas = [[`='Functions'!E${functionsRow}`]];
  writeCell(sheet, "F2", "Function Name");
  sheet.getRange("L2").formulas = [[`='Functions'!D${functionsRow}`]];
  writeCell(sheet, "A3", "Created By");
  writeCell(sheet, "C3", CREATED_BY);
  writeCell(sheet, "F3", "Executed By");
  writeCell(sheet, "L3", EXECUTED_BY);
  writeCell(sheet, "A4", "Lines  of code");
  writeCell(sheet, "C4", definition.lineCount);
  writeCell(sheet, "F4", "Lack of test cases");
  sheet.getRange("L4").formulas = [[`=C4*'Functions'!E6/1000-O7`]];
  writeCell(sheet, "A5", "Test requirement");
  writeCell(sheet, "C5", definition.testRequirement);
  writeCell(sheet, "A6", "Passed");
  writeCell(sheet, "C6", "Failed");
  writeCell(sheet, "F6", "Untested");
  writeCell(sheet, "L6", "N/A/B");
  writeCell(sheet, "O6", "Total Test Cases");

  sheet.getRange("A7").formulas = [["=COUNTIF(F44:J44,\"P\")"]];
  sheet.getRange("C7").formulas = [["=COUNTIF(F44:J44,\"F\")"]];
  sheet.getRange("F7").formulas = [["=COUNTA(F9:J9)-A7-C7"]];
  sheet.getRange("L7").formulas = [["=COUNTIF(F43:J43,\"N\")"]];
  sheet.getRange("M7").formulas = [["=COUNTIF(F43:J43,\"A\")"]];
  sheet.getRange("N7").formulas = [["=COUNTIF(F43:J43,\"B\")"]];
  sheet.getRange("O7").formulas = [["=COUNTA(F9:J9)"]];

  sheet.getRange("F9:J9").values = [["UTCID01", "UTCID02", "UTCID03", "UTCID04", "UTCID05"]];
  writeCell(sheet, "A10", "Condition");
  writeCell(sheet, "B10", "Precondition");
  for (const [rowText, [column, value]] of Object.entries(definition.conditions)) {
    writeCell(sheet, `${column}${rowText}`, value);
  }

  writeCell(sheet, "A32", "Confirm");
  writeCell(sheet, "B32", "Return");
  for (const [rowText, value] of Object.entries(definition.confirmations)) {
    writeCell(sheet, `B${rowText}`, value);
  }

  const markerMatrix = Array.from({ length: 31 }, () => Array(5).fill(null));
  definition.testCases.forEach((testCase, testIndex) => {
    for (const row of testCase.rows) {
      markerMatrix[row - 11][testIndex] = "O";
    }
  });
  sheet.getRange("F11:J41").values = markerMatrix;

  writeCell(sheet, "A43", "Result");
  writeCell(sheet, "B43", "Type(N : Normal, A : Abnormal, B : Boundary)");
  sheet.getRange("F43:J43").values = [definition.testCases.map((testCase) => testCase.type)];
  writeCell(sheet, "B44", "Passed/Failed");
  sheet.getRange("F44:J44").values = [[null, null, null, null, null]];
  writeCell(sheet, "B45", "Executed Date");
  sheet.getRange("F45:J45").values = [[null, null, null, null, null]];
  sheet.getRange("F45:J45").format.numberFormat = "mm/dd/yy";
  writeCell(sheet, "B46", "Defect ID");

  sheet.getRange("B10:D41").format.wrapText = true;
  sheet.getRange("B10:D41").format.autofitRows();
  sheet.getRange("C5:O5").format.rowHeight = 52;
  return sheet;
}

await fs.mkdir(previewDir, { recursive: true });

const input = await FileBlob.load(inputPath);
const workbook = await SpreadsheetFile.importXlsx(input);
const functions = workbook.worksheets.getItem("Functions");
const statistics = workbook.worksheets.getItem("Statistics");
const template = workbook.worksheets.getItem("importStock");

for (let row = 39; row <= 43; row += 1) {
  functions.getRange(`A${row}:H${row}`).copyFrom(functions.getRange("A38:H38"), "all");
}

const functionRows = functionDefinitions.map((definition) => [
  definition.no,
  definition.requirementName,
  definition.className,
  definition.functionName,
  null,
  null,
  definition.description,
  definition.precondition,
]);
functions.getRange("A39:H43").values = functionRows;

functionDefinitions.forEach((definition, index) => {
  const row = 39 + index;
  functions.getRange(`F${row}`).formulas = [[
    `=HYPERLINK("#'${definition.sheetName}'!A1","${definition.sheetName}")`,
  ]];
  createFunctionSheet(workbook, template, definition, row);
});

statistics.getRange("A41:I45").copyTo(statistics.getRange("A47:I51"), "all");
statistics.getRange("A39:I39").copyTo(statistics.getRange("A45:I45"), "all");
for (let row = 39; row <= 44; row += 1) {
  statistics.getRange(`A${row}:I${row}`).copyFrom(statistics.getRange("A38:I38"), "all");
}

const statsDefinitions = [
  { no: 28, sheetName: "adminDeductPenalty" },
  ...functionDefinitions.map((definition) => ({ no: definition.no, sheetName: definition.sheetName })),
];

for (let index = 0; index < statsDefinitions.length; index += 1) {
  const row = 39 + index;
  const definition = statsDefinitions[index];
  statistics.getRange(`A${row}:I${row}`).values = [[
    definition.no,
    definition.sheetName,
    null,
    null,
    null,
    null,
    null,
    null,
    null,
  ]];
  statistics.getRange(`C${row}:I${row}`).formulas = [[
    `='${definition.sheetName}'!A7`,
    `='${definition.sheetName}'!C7`,
    `='${definition.sheetName}'!F7`,
    `='${definition.sheetName}'!L7`,
    `='${definition.sheetName}'!M7`,
    `='${definition.sheetName}'!N7`,
    `='${definition.sheetName}'!O7`,
  ]];
}

statistics.getRange("A45:I45").clear({ applyTo: "contents" });
writeCell(statistics, "B45", "Sub total");
for (const column of ["C", "D", "E", "F", "G", "H", "I"]) {
  statistics.getRange(`${column}45`).formulas = [[`=SUM(${column}12:${column}44)`]];
}

statistics.getRange("A46:I51").clear({ applyTo: "contents" });
writeCell(statistics, "B47", "Test coverage");
statistics.getRange("D47").formulas = [["=(C45+D45)*100/I45"]];
writeCell(statistics, "E47", "%");
writeCell(statistics, "B48", "Test successful coverage");
statistics.getRange("D48").formulas = [["=C45*100/I45"]];
writeCell(statistics, "E48", "%");
writeCell(statistics, "B49", "Normal case");
statistics.getRange("D49").formulas = [["=F45*100/I45"]];
writeCell(statistics, "E49", "%");
writeCell(statistics, "B50", "Abnormal case");
statistics.getRange("D50").formulas = [["=G45*100/I45"]];
writeCell(statistics, "E50", "%");
writeCell(statistics, "B51", "Boundary case");
statistics.getRange("D51").formulas = [["=H45*100/I45"]];
writeCell(statistics, "E51", "%");

const checks = {};
checks.functions = (await workbook.inspect({
  kind: "table",
  range: "Functions!A10:H43",
  include: "values,formulas",
  tableMaxRows: 40,
  tableMaxCols: 8,
  maxChars: 18000,
})).ndjson;
checks.statistics = (await workbook.inspect({
  kind: "table",
  range: "Statistics!A11:I51",
  include: "values,formulas",
  tableMaxRows: 45,
  tableMaxCols: 9,
  maxChars: 18000,
})).ndjson;
checks.errors = (await workbook.inspect({
  kind: "match",
  searchTerm: "#REF!|#DIV/0!|#VALUE!|#NAME\\?|#N/A",
  options: { useRegex: true, maxResults: 300 },
  summary: "final formula error scan",
})).ndjson;
await fs.writeFile(path.join(outputDir, "verification.json"), JSON.stringify(checks, null, 2));

const previewTargets = [
  { sheetName: "Functions", range: "A1:H43" },
  { sheetName: "Statistics", range: "A1:I51" },
  ...functionDefinitions.map((definition) => ({ sheetName: definition.sheetName, range: "A1:O46" })),
];

for (const target of previewTargets) {
  const preview = await workbook.render({
    sheetName: target.sheetName,
    range: target.range,
    scale: 1.5,
    format: "png",
  });
  await fs.writeFile(
    path.join(previewDir, `${target.sheetName}.png`),
    new Uint8Array(await preview.arrayBuffer()),
  );
}

const output = await SpreadsheetFile.exportXlsx(workbook);
await output.save(outputPath);
console.log(outputPath);
