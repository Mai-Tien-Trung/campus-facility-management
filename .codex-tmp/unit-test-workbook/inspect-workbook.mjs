import fs from "node:fs/promises";
import path from "node:path";
import { FileBlob, SpreadsheetFile } from "@oai/artifact-tool";

const inputPath = "C:/Users/Admin/Downloads/Report5_Unit Test (1).xlsx";
const outputDir = "D:/campus-facility-management/.codex-tmp/unit-test-workbook/previews";

await fs.mkdir(outputDir, { recursive: true });

const logPath = "D:/campus-facility-management/.codex-tmp/unit-test-workbook/inspect.log";
await fs.writeFile(logPath, "start\n");

try {
const input = await FileBlob.load(inputPath);
await fs.appendFile(logPath, "loaded file\n");
const workbook = await SpreadsheetFile.importXlsx(input);
await fs.appendFile(logPath, "imported workbook\n");

const summary = await workbook.inspect({
  kind: "workbook,sheet,table",
  maxChars: 20000,
  tableMaxRows: 12,
  tableMaxCols: 16,
  tableMaxCellChars: 160,
});
console.log("SUMMARY");
console.log(summary.ndjson);
await fs.appendFile(logPath, `SUMMARY\n${summary.ndjson}\n`);

const sheets = workbook.worksheets.items;
for (const sheet of sheets) {
  const used = sheet.getUsedRange();
  const region = await workbook.inspect({
    kind: "region",
    sheetId: sheet.name,
    range: used.address,
    maxChars: 30000,
    tableMaxRows: 80,
    tableMaxCols: 24,
    tableMaxCellChars: 220,
  });
  console.log(`REGION ${sheet.name} ${used.address}`);
  console.log(region.ndjson);
  await fs.appendFile(logPath, `REGION ${sheet.name} ${used.address}\n${region.ndjson}\n`);

  const preview = await workbook.render({
    sheetName: sheet.name,
    autoCrop: "all",
    scale: 1,
    format: "png",
  });
  const safeName = sheet.name.replace(/[^a-zA-Z0-9_-]+/g, "-");
  await fs.writeFile(
    path.join(outputDir, `${safeName}.png`),
    new Uint8Array(await preview.arrayBuffer()),
  );
}
await fs.appendFile(logPath, "done\n");
} catch (error) {
  const detail = error instanceof Error ? `${error.stack ?? error.message}` : String(error);
  await fs.appendFile(logPath, `ERROR\n${detail}\n`);
  throw error;
}
