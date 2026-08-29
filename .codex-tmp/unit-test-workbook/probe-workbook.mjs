import fs from "node:fs/promises";
import { FileBlob, SpreadsheetFile } from "@oai/artifact-tool";

const inputPath = "C:/Users/Admin/Downloads/Report5_Unit Test (1).xlsx";
const outputPath = "D:/campus-facility-management/.codex-tmp/unit-test-workbook/probe.json";

const input = await FileBlob.load(inputPath);
const workbook = await SpreadsheetFile.importXlsx(input);
const functions = workbook.worksheets.getItem("Functions");
const statistics = workbook.worksheets.getItem("Statistics");
const template = workbook.worksheets.getItem("importStock");

const payload = {
  sheetNames: workbook.worksheets.items.map((sheet) => sheet.name),
  functions: {
    values: functions.getRange("A10:H45").values,
    formulas: functions.getRange("A10:H45").formulas,
  },
  statistics: {
    values: statistics.getRange("A11:I46").values,
    formulas: statistics.getRange("A11:I46").formulas,
  },
  template: {
    values: template.getRange("A1:Q50").values,
    formulas: template.getRange("A1:Q50").formulas,
  },
  copyHelp: workbook.help("worksheet.copy", {
    include: "index,examples,notes",
    maxChars: 5000,
  }).ndjson,
  hyperlinkHelp: workbook.help("*", {
    search: "hyperlink",
    include: "index,examples,notes",
    maxChars: 5000,
  }).ndjson,
};

await fs.writeFile(outputPath, JSON.stringify(payload, null, 2));
