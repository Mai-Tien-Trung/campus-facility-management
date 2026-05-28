# Implementation Notes — Borrow Module SOLID Refactor

> Tracker required by `.cursorrules` §8. Updated as borrow request/response DTOs and service layer are refactored.

---

## Why this file was missing

The borrow SOLID refactor (request DTO hierarchy, service helpers, response DTO split) was implemented without creating this tracker first. That was an oversight — the rule in `.cursorrules` §8 should be followed at the start of any spec-driven implementation.

---

## Scope

Refactor borrow **request DTOs**, **response DTOs**, and **service layer** to follow SOLID without changing REST API contracts or JSON field names.

---

## Request DTO decisions

### Two hierarchies, not one fat parent

All four request types (`BorrowCreateRequest`, `BorrowUpdateRequest`, `ConfirmReturnDetailRequest`, `ReturnEquipmentRequest`) were **not** placed under a single abstract parent because they represent different API responsibilities (LSP / ISP violation if forced together).

Instead:

| Group | Shared abstraction | Concrete types |
|---|---|---|
| Create / Update | `BorrowRequestPayload` | `BorrowCreateRequest`, `BorrowUpdateRequest` |
| Return flows | `SkuConditionRequest` (composition) | `ReturnEquipmentRequest`, `ConfirmReturnDetailRequest` |

### Package layout

Borrow-related request DTOs live under:

```
dto/request/borrow/
  BorrowRequestPayload.java   (abstract)
  BorrowRequestLine.java
  BorrowCreateRequest.java
  BorrowUpdateRequest.java
  BorrowDisapproveDetailRequest.java

dto/request/returnEquipments/
  SkuConditionRequest.java
  ReturnEquipmentRequest.java
  ConfirmReturnDetailRequest.java
```

Return DTOs were grouped separately because they belong to a distinct sub-flow (user return + admin confirm-return), not borrow create/update.

### `BorrowRequestLine` extracted from inner class

Previously nested as `BorrowCreateRequest.BorrowCreateRequestLine`. Extracted to a top-level type so both create and update share one line-item contract and the service no longer references a nested type from a sibling DTO.

### Lombok: `@SuperBuilder` on inheritance chain

Parent `BorrowRequestPayload` and children `BorrowCreateRequest` / `BorrowUpdateRequest` use `@SuperBuilder`, not `@Builder`. Plain `@Builder` on subclasses breaks builder generation for inherited fields.

### `BorrowCreateRequest.requesterId` kept but unused by service

The field remains on the DTO with `@NotNull`, but the controller resolves the real requester from JWT (`resolveRequesterId`) and the service uses the method parameter — not `request.getRequesterId()`.

**Tradeoff:** Keeping the field avoids a breaking JSON change for clients that already send it. Removing it would be cleaner (SRP) but requires frontend coordination.

**Future option:** Validate that body `requesterId` matches JWT, or remove the field entirely.

### Return API field names unchanged

- Admin confirm: `finalCondition`, `skuConditions`, `adminNote`
- User return item: `returnCondition`, `skuConditions`, `note`

These were **not** unified into one parent field to avoid breaking existing clients. Shared logic lives in service helpers, not in a shared DTO field name.

---

## Service layer decisions

### Shared helpers extracted in `BorrowRequestServiceImpl`

| Helper | Accepts | Used by |
|---|---|---|
| `validateBorrowDates(BorrowRequestPayload)` | Abstract borrow payload | create, update |
| `processBorrowItems(BorrowRequestPayload, BorrowRequest)` | Abstract borrow payload | create, update |
| `toSkuConditionMap(List<SkuConditionRequest>)` | Shared SKU condition list | return, confirm-return |
| `applySkuConditionsToDetail(...)` | SKU condition map | return, confirm-return |

This follows **DIP**: duplicated logic depends on small shared types, not concrete nested inner classes.

### Dependency injection cleanup

`BorrowRequestServiceImpl` and `BorrowRequestController` were updated from field `@Autowired` to `@RequiredArgsConstructor` + `private final` fields, matching `.cursorrules` §4.

`IBorrowRequestService` method signatures were **not** changed — controllers and interface still use concrete request/response types (correct for Spring MVC + Jackson).

---

## Response DTO decisions (Phase 1)

### Inner classes extracted to top-level files

Previously `BorrowResponse` contained nested `BorrowDetailResponse` and `BorrowAssignedSkuResponse`. Extracted to match the Audit module pattern (`AuditSessionResponse` + `AuditSessionItemResponse` as separate files).

```
dto/response/borrow/
  BorrowResponse.java
  BorrowDetailResponse.java
  BorrowAssignedSkuResponse.java
```

### No JSON contract change

Field names and nesting are identical. Only Java package/type structure changed. `BorrowRequestMapper` updated to import the new top-level types.

### Phase 2 not implemented (deferred)

List endpoints (`GET /my`, `/history`, admin list) still return full `BorrowResponse` with nested `details` + `assignedSkus` for every row.

**Future improvement:** Introduce `BorrowSummaryResponse` for paginated list endpoints to reduce payload size and follow ISP. Detail/mutation endpoints would keep full `BorrowResponse`.

---

## Files touched (summary)

### Created
- `dto/request/borrow/BorrowRequestPayload.java`
- `dto/request/borrow/BorrowRequestLine.java`
- `dto/request/returnEquipments/SkuConditionRequest.java`
- `dto/response/borrow/BorrowDetailResponse.java`
- `dto/response/borrow/BorrowAssignedSkuResponse.java`

### Modified
- `dto/request/borrow/BorrowCreateRequest.java` — extends `BorrowRequestPayload`
- `dto/request/borrow/BorrowUpdateRequest.java` — extends `BorrowRequestPayload`
- `dto/request/returnEquipments/ConfirmReturnDetailRequest.java` — uses `SkuConditionRequest`
- `dto/request/returnEquipments/ReturnEquipmentRequest.java` — uses `SkuConditionRequest`
- `dto/response/borrow/BorrowResponse.java` — header only, references top-level detail types
- `mapper/BorrowRequestMapper.java` — updated type references
- `service/implement/BorrowRequestServiceImpl.java` — shared helpers, DI cleanup
- `controller/BorrowRequestController.java` — DI cleanup

### Unchanged (by design)
- REST routes and HTTP methods
- JSON request/response field names
- Database schema / Flyway migrations
- `IBorrowRequestService` public method signatures

---

## Blockers / risks

| Item | Status |
|---|---|
| Frontend sends `requesterId` in create body | Still accepted; service ignores it in favor of JWT |
| List endpoints return full nested details | Performance concern for large pages — Phase 2 addresses this |
| No unit tests added for new helpers | Existing test coverage not expanded in this refactor |

---

## Checklist for future work

- [ ] Phase 2: `BorrowSummaryResponse` for list endpoints
- [ ] Decide fate of `BorrowCreateRequest.requesterId` (remove or validate against JWT)
- [ ] Add mapper/service unit tests for `validateBorrowDates`, `processBorrowItems`, SKU condition helpers

---

## Borrow handover & NOT_COLLECTED (2026-05-28)

### Status `NOT_COLLECTED`

Lecturer did not pick up equipment after approval. Terminal for the borrow leg (no return flow).

### Handover API (Option A)

`PATCH /api/v1/admin/borrow-requests/{requestId}/handover` with body:

```json
{ "collected": true }
{ "collected": false, "adminNote": "optional" }
```

- `collected: true` → `BORROWED` + `markSkusBorrowed()` (BY_SERIAL RESERVED → BORROWED)
- `collected: false` → `NOT_COLLECTED` + `releaseConfirmedLinesInventory()` (only confirmed lines; disapproved lines were already released at APPROVED)

### Auto expiry

- Rule: `APPROVED` and `expectedBorrowDate + 24h < now`
- `BorrowPickupExpiryScheduler` runs every 15 minutes, calls `BorrowAdminService.expireApprovedNotCollected()`
- Sets `NOT_COLLECTED` + auto `adminNote`; same inventory release as manual not-collected

### Migration

`V20260528170000__add_not_collected_borrow_status.sql` — extends `borrow_requests_status_check`.

### Full lifecycle

`PENDING` → `APPROVED` → (`BORROWED` | `NOT_COLLECTED`) → `RETURNING` → `RETURNED` (return only from `BORROWED`)

### Admin borrow history

`GET /api/v1/admin/borrow-requests/history` — statuses: `NOT_COLLECTED`, `BORROWED`, `RETURNED` (optional `?status=` for one of them; optional `keyword`, pagination).
