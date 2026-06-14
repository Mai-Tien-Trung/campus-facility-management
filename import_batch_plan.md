# Implementation Plan — Quản lý Lô Nhập Kho (Import Batch)

> **Ngày:** 14/06/2026  
> **Status:** 📋 Chờ review — chưa implement  
> **Scope:** Backend (`d:\campus-facility-management`)

---

## 1. Bối cảnh & Mục tiêu

Hiện tại mỗi lần gọi `POST /api/v1/equipments/{id}/import`, hệ thống tạo các SKU nhưng **không lưu lại thông tin về đợt nhập kho đó** (không có label lô, không biết lần nhập nào sinh ra SKU nào).

**Mục tiêu:** Thêm khái niệm **Lô nhập kho (Import Batch)** — mỗi lần nhập = 1 bản ghi `import_batch`. Các SKU sinh ra từ lần nhập đó được gắn `batch_id`. FE có thể filter SKU theo lô hoặc theo khoảng ngày bảo hành.

---

## 2. Thay đổi Database Schema

### Bảng mới: `import_batches`

```sql
CREATE TABLE import_batches (
    id                  UUID        NOT NULL DEFAULT uuid_generate_v4(),
    equipment_id        UUID        NOT NULL,     -- FK → equipment(id)
    batch_code          VARCHAR(30) NOT NULL,     -- Mã lô tự sinh: IMP-{prefix}-{YYYYMMDD}-{seq}
    quantity            INT         NOT NULL,     -- Số lượng nhập trong lô này
    warranty_expires_at TIMESTAMPTZ,             -- Ngày HH chung cho toàn bộ lô
    supplier            VARCHAR(200),             -- Nhà cung cấp (optional)
    note                TEXT,                    -- Ghi chú admin (optional)
    imported_by         UUID,                    -- FK → users(id) (admin thực hiện)
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (id)
);
```

### Thay đổi bảng `equipment_skus` (thêm 1 column):

```sql
ALTER TABLE equipment_skus
    ADD COLUMN batch_id UUID REFERENCES import_batches(id) ON DELETE SET NULL;
```

> ⚠️ **Nullable** — SKU cũ trước khi có tính năng này (`batch_id = NULL`) vẫn hoạt động bình thường.

---

## 3. Các file cần tạo / sửa

### 3.1 Tạo mới

| File | Mô tả |
|---|---|
| `V20260614210000__create_import_batches.sql` | Migration SQL |
| `entity/ImportBatch.java` | JPA Entity |
| `repository/ImportBatchRepository.java` | Spring Data Repository |
| `dto/response/ImportBatchResponse.java` | DTO trả về thông tin lô |

### 3.2 Sửa file hiện có

| File | Thay đổi |
|---|---|
| `entity/EquipmentSku.java` | Thêm field `@ManyToOne ImportBatch batch` |
| `dto/response/EquipmentSkuResponse.java` | Thêm field `UUID batchId` + `String batchCode` |
| `dto/response/ImportStockResponse.java` | Thêm field `ImportBatchResponse batch` |
| `service/EquipmentService.java` | Thêm khai báo `getImportBatches()` + sửa signature `getSkusByEquipment()` |
| `service/implement/EquipmentServiceImpl.java` | Sửa `importStock()` tạo batch trước; thêm `getImportBatches()`; sửa `getSkusByEquipment()` thêm filter |
| `controller/EquipmentController.java` | Thêm endpoint `GET /{id}/batches`; sửa `GET /{id}/items` thêm query params |

---

## 4. Logic xử lý trong `importStock()`

**Hiện tại:**
```
1. Tìm equipment (lock)
2. Tăng totalQuantity + availableQuantity
3. Tạo từng EquipmentSku (chỉ set warrantyExpiresAt)
4. Return ImportStockResponse
```

**Sau khi thêm batch:**
```
1. Tìm equipment (lock)
2. Tăng totalQuantity + availableQuantity
3. Tạo ImportBatch (batchCode tự sinh, lưu supplier/note/warrantyExpiresAt)
4. Tạo từng EquipmentSku, gán batch = batchVừaTạo
5. Return ImportStockResponse (kèm thông tin batch)
```

**Quy tắc sinh `batchCode`:**
```
IMP-{PREFIX}-{YYYYMMDD}-{SEQ}
Ví dụ: IMP-GHE-20260614-001
         IMP-GHE-20260614-002  (lô thứ 2 cùng ngày)
```
Trong đó:
- `PREFIX` = 3 ký tự đầu tên equipment (giống cách sinh `skuCode`)
- `YYYYMMDD` = ngày nhập theo giờ Hà Nội
- `SEQ` = số thứ tự lô của thiết bị đó trong ngày đó (001, 002...)

---

## 5. API mới / sửa

### API B1 — `GET /api/v1/equipments/{id}/batches`
> Lấy danh sách tất cả lô nhập kho của 1 thiết bị, sắp xếp mới nhất trước.

**Response mẫu:**
```json
{
  "success": true,
  "message": "Import batches retrieved successfully.",
  "data": [
    {
      "id": "uuid-batch-2",
      "batchCode": "IMP-GHE-20260614-002",
      "quantity": 20,
      "warrantyExpiresAt": "2028-06-14T00:00:00+07:00",
      "supplier": "Công ty Xuân Hòa",
      "note": "Lô ghế bổ sung sân thể thao",
      "importedByName": "Admin Trung",
      "createdAt": "2026-06-14T15:30:00+07:00"
    },
    {
      "id": "uuid-batch-1",
      "batchCode": "IMP-GHE-20260614-001",
      "quantity": 30,
      "warrantyExpiresAt": "2027-12-31T00:00:00+07:00",
      "supplier": "Công ty ABC",
      "note": null,
      "importedByName": "Admin Trung",
      "createdAt": "2026-06-14T08:00:00+07:00"
    }
  ]
}
```

---

### API #19 (sửa) — `GET /api/v1/equipments/{id}/items`
> Thêm 3 query params mới (tất cả optional, có thể kết hợp):

| Query Param | Kiểu | Mô tả |
|---|---|---|
| `status` | `string` | Filter theo trạng thái SKU (hiện có) |
| `batchId` | `UUID` | **MỚI** — filter SKU thuộc lô nhập cụ thể |
| `warrantyFrom` | `string (ISO date)` | **MỚI** — bảo hành hết hạn từ ngày này trở đi |
| `warrantyTo` | `string (ISO date)` | **MỚI** — bảo hành hết hạn đến ngày này |

**Ví dụ gọi:**
```
# Lấy SKU của lô IMP-GHE-20260614-001
GET /api/v1/equipments/{id}/items?batchId=uuid-batch-1

# Lấy SKU hết hạn bảo hành trong năm 2027
GET /api/v1/equipments/{id}/items?warrantyFrom=2027-01-01&warrantyTo=2027-12-31

# Kết hợp: SKU của lô 2 còn trạng thái AVAILABLE
GET /api/v1/equipments/{id}/items?batchId=uuid-batch-2&status=AVAILABLE
```

---

## 6. Response EquipmentSku sau khi thêm batch

```json
{
  "id": "uuid-sku",
  "skuCode": "GHE-AB12-001",
  "status": "AVAILABLE",
  "notes": null,
  "updatedAt": "2026-06-14T...",
  "warrantyExpiresAt": "2027-12-31T...",
  "warrantyDocUrl": null,
  "batchId": "uuid-batch-1",
  "batchCode": "IMP-GHE-20260614-001"
}
```

---

## 7. Thứ tự implement (để tránh compile error)

```
Bước 1: Tạo migration SQL
Bước 2: Tạo entity ImportBatch.java
Bước 3: Tạo ImportBatchRepository.java
Bước 4: Tạo ImportBatchResponse.java
Bước 5: Sửa EquipmentSku.java — thêm field batch
Bước 6: Sửa EquipmentSkuResponse.java — thêm batchId, batchCode
Bước 7: Sửa ImportStockResponse.java — thêm field batch
Bước 8: Sửa EquipmentService.java — khai báo API mới
Bước 9: Sửa EquipmentServiceImpl.java — logic importStock() + getImportBatches() + filter SKU
Bước 10: Sửa EquipmentController.java — thêm endpoint + query params
Bước 11: mvnw compile để kiểm tra
```

---

## 8. Checklist để FE tham khảo

- [ ] Sau khi implement, `ImportStockResponse` sẽ trả thêm field `batch`
- [ ] Dropdown "Chọn lô" trên FE → gọi `GET /equipments/{id}/batches`
- [ ] Filter SKU theo lô → gọi `GET /equipments/{id}/items?batchId=...`
- [ ] Filter theo ngày bảo hành → thêm `warrantyFrom` và/hoặc `warrantyTo`
- [ ] Mỗi SKU trong response sẽ có thêm `batchId` và `batchCode`
- [ ] SKU cũ (trước khi có feature này) sẽ có `batchId = null`, `batchCode = null`

---

## 9. Câu hỏi cần xác nhận trước khi implement

> 1. `batchCode` nên tự sinh theo quy tắc `IMP-{PREFIX}-{YYYYMMDD}-{SEQ}` như trên, hay Admin muốn tự nhập tên lô?
> 2. Có cần API **sửa thông tin lô** (`PUT /batches/{batchId}`) không, hay chỉ xem và filter?
> 3. Có cần API **xóa lô** không? (Phức tạp vì xóa lô sẽ set `batch_id = null` trên các SKU liên quan)
