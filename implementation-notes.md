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
