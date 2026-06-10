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

### `BorrowCreateRequest.requesterId` removed (2026-06-06)

The field was originally kept with `@NotNull`, but this caused **every create request to fail** with
a `400 "Requester ID is required."` validation error because the frontend (correctly) does not
send `requesterId` in the body — the controller resolves it from JWT.

**Fix:** Removed the field entirely from `BorrowCreateRequest`. The class now only inherits from
`BorrowRequestPayload`. Requester identity is always taken from `resolveRequesterId(httpRequest)` in
the controller and passed as a separate argument to the service.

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
| ~~Frontend sends `requesterId` in create body~~ | **Resolved 2026-06-06** — field removed from DTO |
| List endpoints return full nested details | Performance concern for large pages — Phase 2 addresses this |
| No unit tests added for new helpers | Existing test coverage not expanded in this refactor |

---

## Checklist for future work

- [ ] Phase 2: `BorrowSummaryResponse` for list endpoints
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

`GET /api/v1/admin/borrow-requests/history` — statuses: `NOT_COLLECTED`, `BORROWED`, `RETURNED`, `REJECTED` (optional `?status=` for one of them; optional `keyword`, pagination).

### Flyway / Hibernate startup

- `spring.jpa.hibernate.ddl-auto=none` (schema owned by Flyway only).
- `FlywayConfig`: migrate eagerly in `@Bean` factory; `entityManagerFactory` depends on `flyway` via `BeanFactoryPostProcessor`.
- `V20260606100000__ensure_admin_notifications_table.sql` — idempotent repair if `admin_notifications` was missing when `validate` ran before migrations.

## Borrow `eventLocation` (2026-06-03)

- DB: `borrow_requests.event_location` VARCHAR(300), nullable for legacy rows.
- Create/update payload: `eventLocation` required (`@NotBlank` on `BorrowRequestPayload`).
- Response: `BorrowResponse.eventLocation` on all borrow read endpoints.

---

## Borrow workflow email notifications (2026-06-04)

### Scope

Full + reminders — **11 email types** wired into the borrow workflow as specified in
`borrow_email_notifications_597a147c.plan.md`:

| #   | Recipient | Trigger                                  | Template                              |
|-----|-----------|------------------------------------------|---------------------------------------|
| A1  | All admins| `BorrowUserServiceImpl.createBorrowRequest` → PENDING | `borrow-admin-new-request`        |
| A2  | All admins| `BorrowUserServiceImpl.returnEquipment` → RETURNING   | `borrow-admin-return-submitted`   |
| A3  | All admins| Scheduler: PENDING > N hours              | `borrow-admin-stale-pending`         |
| A4  | All admins| `BorrowUserServiceImpl.cancelBorrowRequest` → CANCELLED | `borrow-admin-cancelled`        |
| U1  | Requester | `BorrowInventoryHelper.resolveRequestStatus` → APPROVED| `borrow-user-approved`           |
| U2  | Requester | `BorrowInventoryHelper.resolveRequestStatus` → REJECTED| `borrow-user-rejected`           |
| U3  | Requester | `BorrowAdminServiceImpl.confirmHandover(collected=true)` → BORROWED | `borrow-user-handover-borrowed` |
| U4  | Requester | `BorrowAdminServiceImpl.confirmHandover(collected=false)` → NOT_COLLECTED | `borrow-user-not-collected` |
| U5  | Requester | `BorrowAdminServiceImpl.expireApprovedNotCollected()` (auto) | `borrow-user-not-collected-auto` |
| U6  | Requester | `BorrowAdminServiceImpl.confirmReturnDetail` (when → RETURNED) | `borrow-user-return-confirmed`|
| U7  | Requester | Scheduler: APPROVED, pickup deadline within N hours | `borrow-user-pickup-reminder`       |

### Architecture

```
BorrowEmailType (enum)
   ↓ templateName + subject + audience
EmailService.sendBorrowEmail(type, recipient, model)   @Async  → SendGrid
   ↑ called by
BorrowNotificationServiceImpl
   ├─ broadcastAdmin()        → UserRepository.findActiveAdmins()
   ├─ sendUser()              → UserRepository.findById(requesterId)
   ├─ idempotencyService.markSent()    REQUIRES_NEW txn
   └─ TransactionSynchronization.afterCommit()  → defers send until outer txn commits
```

### Idempotency

New table `borrow_email_sent` (`V20260604100000`):

- One-shot emails (A1, A2, A4, U1–U6): unique `(borrow_request_id, email_type, recipient_email)`.
- Reminders (A3, U7): same constraint with date-bucket suffix (`"ADMIN_STALE_PENDING:2026-06-02"`).
- Insert runs in `Propagation.REQUIRES_NEW` via `BorrowEmailIdempotencyService` so a duplicate
  doesn't roll back the borrow workflow transaction.

### Deferred dispatch

`deferAfterCommit` registers a `TransactionSynchronization` so that emails fire **only after
the borrow workflow transaction commits**. Prevents emails leaking out for rolled-back actions.
When called outside a Spring transaction (scheduler reminder paths), runs inline.

### Schedulers

- `BorrowPickupExpiryScheduler` (existing) — every 15 min; transitions auto NOT_COLLECTED and
  fires U5 via the notification service.
- `BorrowEmailReminderScheduler` (new):
  - `0 0 * * * *` (every hour) — A3 stale PENDING reminders.
  - `0 30 * * * *` (every hour at :30) — U7 pickup reminders for requests due within N hours.

### Config

`application.properties` (defaults match spec):

```properties
app.borrow.email.reminder.pending-hours=24
app.borrow.email.reminder.pickup-hours-before=24
```

### Manual verification matrix

To exercise all 11 types end-to-end against SendGrid, run these scenarios with a test lecturer +
admin account (each step lists the user-facing UI action and the resulting email):

1. **A1** — Lecturer creates a new borrow request → admin inboxes receive *Đơn mượn mới chờ duyệt*.
2. **U1** — Admin confirms every line, status flips to APPROVED → lecturer receives *Đơn mượn đã được duyệt*.
3. **U2** — Re-run with a new request and disapprove all lines → lecturer receives *Đơn mượn đã bị từ chối*.
4. **U3** — Admin clicks "Đã bàn giao" on an APPROVED request → lecturer receives *Bàn giao thiết bị thành công*.
5. **U4** — Admin clicks "Không đến nhận" on an APPROVED request → lecturer receives *Đơn mượn được ghi nhận không đến nhận*.
6. **U5** — Mock an APPROVED request with `expected_borrow_date < now() - 24h` and wait for `BorrowPickupExpiryScheduler` (15-min cron) — or call the service directly — → lecturer receives *Đơn mượn đã hết hạn nhận thiết bị*.
7. **A2** — From a BORROWED request, lecturer submits return → admin inboxes receive *Đơn trả thiết bị chờ xác nhận*.
8. **U6** — Admin confirms return for the last remaining line, request flips to RETURNED → lecturer receives *Đã xác nhận trả thiết bị — đơn hoàn tất*.
9. **A4** — Lecturer cancels a PENDING request → admin inboxes receive *Người mượn đã huỷ đơn*.
10. **A3** — Insert a PENDING request older than 24h (or temporarily set `app.borrow.email.reminder.pending-hours=0`) and trigger `BorrowEmailReminderScheduler.remindStalePendingRequests()` → admin inboxes receive *Nhắc nhở: đơn mượn chưa được duyệt*. The same hour will not re-send (date-bucket idempotency).
11. **U7** — Create an APPROVED request with `expected_borrow_date` ~12h in the future and trigger `BorrowEmailReminderScheduler.remindUpcomingPickups()` → lecturer receives *Nhắc lịch nhận thiết bị sắp tới*.

After each trigger, check the `borrow_email_sent` table — a row should appear per
`(borrow_request_id, email_type, recipient_email)` (reminders include a `:yyyy-MM-dd` suffix).
Re-running the same trigger on the same day must skip the send (verify in service logs:
`"[BorrowEmail] ... skipped — already sent ..."`).

---

## Borrow in-app notifications — Phase 2 (2026-06-05)

### Delivered

| Layer | Implementation |
|-------|----------------|
| DB | `V20260605100000` — extend `notifications.type` CHECK; `borrow_inapp_sent` idempotency |
| Entity | `InAppNotification`, `BorrowInAppSent` |
| In-app dispatch | `BorrowInAppNotificationServiceImpl` — persist row + `SseNotificationService.sendToUser` |
| Hooks | Same `BorrowNotificationServiceImpl` hooks as email (`deferInApp` after commit) |
| REST | `NotificationController` — `/notifications/my`, unread-count, mark read |
| SSE | Existing `GET /notifications/stream` (unchanged); events use `InAppNotificationType.name()` |
| FE | `use-notifications`, `use-notification-sse`, `use-unread-notification-count`; badge on user + admin layout; `/admin/notifications` reuses user page |

### Type mapping (email → in-app)

`InAppNotificationType.fromBorrowEmail(BorrowEmailType)` — U4 and U5 both map to `BORROW_NOT_COLLECTED`.

### Admin UX

Admins receive rows in `notifications` (per `user_id`) and SSE when subscribed on admin layout. List UI: `/admin/notifications`. Admin notification clicks route to `/admin/borrow-requests` via `ADMIN_NOTIFICATION_TYPES`.

---

## Serial picker removal — frontend/backend alignment (2026-06-06)

### Background

Backend `BorrowUserServiceImpl.processSerialItem` auto-assigns the first N `AVAILABLE` SKUs (FIFO,
pessimistic write lock) when `selectedSkuIds` is null or empty. The frontend previously showed a
`SerialPicker` component that let users choose individual serials — conflicting with this behaviour.

### Frontend changes

| File | Change |
|---|---|
| `app/user/borrows/_components/equipment-picker.tsx` | Removed `SerialPicker`; `BY_SERIAL` now uses the same quantity stepper as `BY_QUANTITY`; note added: "Mã serial sẽ được hệ thống tự động phân bổ khi gửi yêu cầu." |
| `app/user/borrows/_components/borrow-form.tsx` | Removed serial validation; payload sends only `{ equipmentId, quantity }` — no `selectedSkuIds` |
| `app/user/borrows/new/page.tsx` | Tip updated: serial = quantity only, system auto-assigns |
| `app/user/borrows/[id]/edit/page.tsx` | Removed `getAvailableSkusOfEquipment` call and `selectedSkuIds`/`selectedSkuCodes` hydration; edit maps to `{ equipmentId, equipmentName, quantity, availableQuantity }` only |

### Edit page `availableQuantity` cap

When editing a `PENDING` request, available stock is computed as `baseAvailable + requestedQuantity`
because the request currently holds that inventory. This prevents a spurious "insufficient stock"
error when the user re-saves without changing quantity.

### What still shows serials (read-only)

`borrow-items-table.tsx` displays assigned serials after approval/handover.  
`return-equipment-dialog.tsx` lets the user pick per-SKU return condition.  
Both are correct: serials are assigned by the system, not chosen at request time.

---

## `availableQuantity` not updated for `BY_SERIAL` equipment (2026-06-06)

### Root cause

`processSerialItem` sets SKU statuses `AVAILABLE → RESERVED` but never called
`equipment.setAvailableQuantity(...)`. Likewise, `releaseDetailInventory` and
`releaseReturnedDetailInventory` flipped SKU statuses back without updating the field.
`BY_QUANTITY` was always correct (explicit calls existed). `BY_SERIAL` was silently broken.

The `availableQuantity` column is actively maintained by the equipment admin flow (adding SKUs via
`EquipmentServiceImpl`), so the borrow flow must mirror those changes.

### Fixes (3 locations)

| Method | Event | Change |
|---|---|---|
| `BorrowUserServiceImpl.processSerialItem` | Create borrow | `availableQuantity -= lockedSkus.size()` after reserving |
| `BorrowInventoryHelper.releaseDetailInventory` (BY_SERIAL) | Cancel / reject / disapprove | count SKUs flipped `RESERVED→AVAILABLE`; `availableQuantity += count` |
| `BorrowInventoryHelper.releaseReturnedDetailInventory` (BY_SERIAL) | Confirm return | count SKUs returned as `AVAILABLE` (not DAMAGED/LOST); `availableQuantity += count` |

`markSkusBorrowed` (`RESERVED → BORROWED` on handover) requires no change — `availableQuantity`
was already decremented when the SKU was reserved.

---

## `NOT_COLLECTED` DB constraint missing (2026-06-06)

### Root cause

`V20260602120000__create_borrow_flow_entities.sql` (lines 24–34) rebuilt
`borrow_requests_status_check` from scratch but omitted `NOT_COLLECTED`, silently overwriting the
correct list added by `V20260528170000__add_not_collected_borrow_status.sql` which ran earlier.

Both the manual admin flow (`confirmHandover` with `collected=false`) and the auto-expiry scheduler
(`BorrowPickupExpiryScheduler`) were broken: writing `NOT_COLLECTED` to the DB raised
`DataIntegrityViolationException`.

### Fix

New migration `V20260606120000__fix_borrow_status_check_add_not_collected.sql`:
- Drops `borrow_requests_status_check`
- Recreates it with the full set: `PENDING | APPROVED | REJECTED | BORROWED | NOT_COLLECTED | RETURNING | RETURNED | CANCELLED`

### Lesson

When a later migration rebuilds a constraint previously modified by an earlier migration, it must
include **all** values from all earlier migrations. Always derive the full list from the most recent
correct definition rather than copying from an older baseline.

---

## Borrow API — full workflow reference

### Status lifecycle

```
PENDING ──► APPROVED ──► BORROWED ──► RETURNING ──► RETURNED
   │            │                                        ▲
   │            └──► REJECTED (all lines disapproved)   │
   │            └──► NOT_COLLECTED (not picked up)      │
   └──► CANCELLED (user cancels while PENDING)     (from BORROWED only)
```

---

### User APIs — `BorrowRequestController` (`/api/v1/borrow-requests`)

All endpoints require the caller to be authenticated (`isAuthenticated()`). Requester identity is
always resolved from the JWT token — never from the request body.

#### `POST /api/v1/borrow-requests` — Create borrow request

**Auth:** Any authenticated user  
**Body:** `application/json`

```json
{
  "eventPurpose": "string (required)",
  "eventLocation": "string (required)",
  "expectedBorrowDate": "2026-06-10T08:00:00+07:00",
  "expectedReturnDate": "2026-06-11T08:00:00+07:00",
  "items": [
    { "equipmentId": "uuid", "quantity": 2 }
  ]
}
```

**Workflow:**
1. Validate dates (`expectedBorrowDate` must be before `expectedReturnDate`).
2. For each item line:
   - `BY_QUANTITY`: check `availableQuantity >= quantity`; decrement `availableQuantity`.
   - `BY_SERIAL`: auto-select first N `AVAILABLE` SKUs (FIFO, pessimistic write lock); set SKU status → `RESERVED`; decrement equipment `availableQuantity`.
3. Persist `BorrowRequest` (status = `PENDING`) with detail rows.
4. Trigger notification: email A1 (all admins) + in-app.

**Response:** `201 Created` — full `BorrowResponse`.

---

#### `GET /api/v1/borrow-requests/my` — My active requests

**Auth:** Any authenticated user  
**Query params:** `status` (optional), `page` (default 0), `size` (default 10)  
**Sort:** `createdAt DESC`

Returns paginated list of the caller's own borrow requests, filtered by status if provided.

---

#### `GET /api/v1/borrow-requests/history` — My borrow history

**Auth:** Any authenticated user  
**Query params:** `page` (default 0), `size` (default 10)

Returns requests in terminal statuses: `APPROVED`, `BORROWED`, `NOT_COLLECTED`, `RETURNING`,
`RETURNED`, `REJECTED`. Excludes `PENDING` and `CANCELLED`.

---

#### `GET /api/v1/borrow-requests/{id}` — Get one request

**Auth:** Owner only (returns 404 if requester ≠ owner)

Returns full `BorrowResponse` including all detail lines and assigned SKUs.

---

#### `PUT /api/v1/borrow-requests/{id}` — Update request

**Auth:** Owner only  
**Precondition:** status = `PENDING`  
**Body:** same shape as create

**Workflow:**
1. Validate ownership and `PENDING` status.
2. Release all existing inventory (reverse of create: SKUs → `AVAILABLE`, quantities restored).
3. Clear detail rows from the request.
4. Re-run full `processBorrowItems` logic with the new payload (same as create).
5. Persist updated request.

---

#### `DELETE /api/v1/borrow-requests/{id}` — Cancel request

**Auth:** Owner only  
**Precondition:** status = `PENDING`

**Workflow:**
1. Release all inventory (SKUs → `AVAILABLE`, quantities restored, `availableQuantity` incremented for both types).
2. Set status → `CANCELLED`.
3. Trigger notification: email A4 (all admins) + in-app.

---

#### `POST /api/v1/borrow-requests/{id}/return` — Submit return

**Auth:** Owner only  
**Precondition:** status = `BORROWED`  
**Content-Type:** `multipart/form-data`

**Parts:**
- `request` (JSON, `application/json`): `ReturnEquipmentRequest`

```json
{
  "items": [
    {
      "detailId": "uuid",
      "note": "optional note",
      "returnCondition": "GOOD|DAMAGED|LOST",
      "skuConditions": [
        { "skuId": "uuid", "condition": "GOOD|DAMAGED|LOST" }
      ]
    }
  ]
}
```

- `image_<detailId>` (file, optional): one image file per detail line

**Workflow:**
1. Validate status = `BORROWED`.
2. For each item line: record `returnNote`, upload image to Cloudinary if provided.
   - `BY_QUANTITY`: require `returnCondition`; set `detail.returnCondition`.
   - `BY_SERIAL`: apply per-SKU conditions via `skuConditions` map.
3. Set status → `RETURNING`, set `actualReturnDate = now()`.
4. Inventory is **not** released yet — admin confirms return next.
5. Trigger notification: email A2 (all admins) + in-app.

---

### Admin APIs — `BorrowAdminRequestController` (`/api/v1/admin/borrow-requests`)

All endpoints require `ROLE_ADMIN`. No requester-ID resolution — admin acts on any request.

#### `GET /api/v1/admin/borrow-requests` — List all requests

**Query params:** `status` (optional), `keyword` (optional — searches name/email of requester),
`page` (default 0), `size` (default 20)

Returns all requests system-wide. Keyword search loads all users and filters in memory (suitable
for small user tables; consider DB-side search if scale increases).

---

#### `GET /api/v1/admin/borrow-requests/history` — Admin history

**Query params:** `status` (one of `NOT_COLLECTED | BORROWED | RETURNED | REJECTED`; omit = all four),
`keyword`, `page`, `size`

Returns closed/terminal requests only.

---

#### `PATCH /api/v1/admin/borrow-requests/{requestId}/items/{detailId}/confirm` — Confirm one line

**Precondition:** request status = `PENDING`

**Workflow:**
1. Set `detail.confirmedByAdmin = true`, `detail.disapprovedByAdmin = false`.
2. Call `resolveRequestStatus`:
   - Not all lines decided yet → no status change, return current state.
   - All lines decided, ≥1 confirmed → status → `APPROVED`; release inventory of disapproved lines (SKUs → `AVAILABLE`, quantity restored).
   - All lines disapproved → status → `REJECTED`; release all inventory.
3. Trigger notification on status change: U1 (APPROVED) or U2 (REJECTED) email + in-app.

---

#### `PATCH /api/v1/admin/borrow-requests/{requestId}/items/{detailId}/disapprove` — Disapprove one line

**Precondition:** request status = `PENDING`  
**Body:**

```json
{ "note": "reason for disapproval (required)" }
```

**Workflow:**
1. Set `detail.disapprovedByAdmin = true`, record `disapproveNote`.
2. Same `resolveRequestStatus` logic as confirm above.
3. Trigger notification on status change: U1 / U2 email + in-app.

---

#### `PATCH /api/v1/admin/borrow-requests/{requestId}/handover` — Confirm handover

**Precondition:** request status = `APPROVED`  
**Body:**

```json
{ "collected": true }
{ "collected": false, "adminNote": "optional" }
```

**Workflow — `collected: true` (equipment handed over):**
1. Set `BY_SERIAL` SKUs of confirmed lines: `RESERVED → BORROWED`.
2. Status → `BORROWED`.
3. Trigger notification: U3 email + in-app.

**Workflow — `collected: false` (lecturer did not show up):**
1. Release inventory of **confirmed** lines only (disapproved lines were already released at APPROVED):
   - `BY_SERIAL`: `RESERVED → AVAILABLE`, increment `availableQuantity`.
   - `BY_QUANTITY`: increment `availableQuantity`.
2. Status → `NOT_COLLECTED`; optionally record `adminNote`.
3. Trigger notification: U4 email + in-app.

> **Auto NOT_COLLECTED:** `BorrowPickupExpiryScheduler` runs every 15 min; calls
> `expireApprovedNotCollected()` which applies the same `collected: false` logic to any
> `APPROVED` request where `expectedBorrowDate + 24h < now`. Fires U5 notification instead of U4.

---

#### `PATCH /api/v1/admin/borrow-requests/{requestId}/items/{detailId}/confirm-return` — Confirm return of one line

**Precondition:** request status = `RETURNING`; `detail.confirmedByAdmin = true`; `detail.returnConfirmedByAdmin = false`  
**Body** (optional):

```json
{
  "finalCondition": "GOOD|DAMAGED|LOST",
  "skuConditions": [{ "skuId": "uuid", "condition": "GOOD|DAMAGED|LOST" }],
  "adminNote": "optional override note"
}
```

**Workflow:**
1. Apply admin-override conditions:
   - `BY_QUANTITY`: set `detail.returnCondition` to `finalCondition` if provided.
   - `BY_SERIAL`: override per-SKU conditions via `skuConditions` map if provided.
2. Release inventory (`releaseReturnedDetailInventory`):
   - `BY_QUANTITY`: increment `availableQuantity` unconditionally.
   - `BY_SERIAL`: for each SKU — `AVAILABLE` condition → SKU status `AVAILABLE` + increment `availableQuantity`; `DAMAGED` → `DAMAGED`; `LOST` → `LOST`.
3. Set `detail.returnConfirmedByAdmin = true`.
4. If **all** confirmed lines now have `returnConfirmedByAdmin = true` → request status → `RETURNED`.
5. Trigger notification on RETURNED: U6 email + in-app.

---

### Inventory summary table

| Event | BY_QUANTITY | BY_SERIAL |
|---|---|---|
| Create borrow | `availableQty -= qty` | SKU → `RESERVED`; `availableQty -= N` |
| Update borrow | Full release then re-apply | Full release then re-apply |
| Cancel (PENDING) | `availableQty += qty` | SKU → `AVAILABLE`; `availableQty += N` |
| Disapprove line | `availableQty += qty` | SKU → `AVAILABLE`; `availableQty += N` |
| Reject (all disapproved) | `availableQty += qty` per line | SKU → `AVAILABLE`; `availableQty += N` per line |
| Handover collected | no change | SKU `RESERVED → BORROWED` |
| NOT_COLLECTED (confirmed lines) | `availableQty += qty` | SKU `RESERVED → AVAILABLE`; `availableQty += N` |
| Confirm return — GOOD | `availableQty += qty` | SKU `BORROWED → AVAILABLE`; `availableQty += 1` per SKU |
| Confirm return — DAMAGED | **no change** | SKU → `DAMAGED` (no qty change) |
| Confirm return — LOST | **no change** | SKU → `LOST` (no qty change) |

---

## 30-minute DRAFT grace period (2026-06-06)

### Business rule

After a user creates a borrow request, it enters a **DRAFT** state for 30 minutes. During this window:
- The request is **invisible to admins** (excluded from all admin list queries).
- The user **can update or cancel** the request freely.
- After 30 minutes, a scheduler automatically promotes the request to **PENDING** and fires the A1 admin notification.
- Once `PENDING`, the user **can no longer modify or cancel** it.

### Status transition added

```
DRAFT ──(30 min, scheduler)──→ PENDING → (existing workflow...)
DRAFT ──(user cancel)─────────→ CANCELLED  (no admin notification — admin never knew)
```

### Architectural decisions

| Decision | Rationale |
|---|---|
| New `DRAFT` status vs. `submitted_at` column | `DRAFT` keeps the query simple (`WHERE status != DRAFT`). A `submitted_at` column would require null-checks in every admin query. |
| Scheduler fires A1 (not `createBorrowRequest`) | Admin should only be notified after the draft window closes and the request is irrevocably submitted. Firing A1 at creation would notify admin of an editable request. |
| No A4 (cancel) notification for DRAFT cancels | Admin was never aware of the DRAFT, so no cancellation email is needed. |
| 30-min window via `createdAt + windowMinutes` | Avoids a separate `edit_deadline` DB column. The deadline is computed on the fly by both backend and frontend (`editDeadline` field in response). |

### Files changed

**Backend**
- `V20260606180000__add_draft_borrow_status.sql` — adds `DRAFT` to `borrow_requests_status_check`.
- `BorrowStatus.java` — new `DRAFT` variant.
- `BorrowRequest.java` — default status changed to `DRAFT`.
- `application.properties` — `app.borrow.draft.window-minutes=30`.
- `BorrowResponse.java` — new `editDeadline` field (null when not DRAFT).
- `BorrowRequestMapper.java` — computes `editDeadline = createdAt + windowMinutes` for DRAFT.
- `BorrowRequestRepository.java` — `findAllForAdmin` always excludes DRAFT; new `findDraftRequestsPastWindow`.
- `BorrowUserServiceImpl.java` — create→DRAFT (no notification); update/cancel guard checks DRAFT+window; `findOwnedDraftRequest` replaces `findOwnedPendingRequest`.
- `BorrowDraftPromotionScheduler.java` — runs every 5 min, promotes expired DRAFT→PENDING, fires `onRequestCreated`.

**Frontend**
- `constants.ts` — `DRAFT` added to `BORROW_STATUS`, label "Đang soạn", violet color.
- `lib/user-api.ts` — `BorrowRequest.editDeadline?: string | null`.
- `borrow-status-tabs.tsx` — DRAFT tab added.
- `borrow-table.tsx` — edit/cancel buttons now shown for DRAFT (not PENDING); live countdown shown.
- `[id]/page.tsx` — DRAFT banner with edit deadline; edit/cancel visible only within window.
- `use-borrows.ts` — creation toast updated to mention 30-minute window.
