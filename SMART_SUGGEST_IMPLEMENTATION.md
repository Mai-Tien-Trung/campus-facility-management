# Smart Equipment Suggestion System - Implementation Summary

## Overview
Implemented a frequency-based smart suggestion system that recommends equipment to users after successful venue booking based on historical borrow patterns.

## Architecture Decision
**Dropped admin-curated approach** in favor of pure data-driven ranking:
- Queries historical `borrow_requests` + `borrow_request_lines` to find equipment frequently borrowed alongside venue bookings
- Uses hybrid ranking: venue-global frequency + user-specific history boost (0.5x multiplier)
- No persistent `equipment_suggestions` table needed

## What Changed

### Deleted (Admin Scaffold)
- `EquipmentSuggestionController.java` (admin CRUD endpoints)
- `EquipmentSuggestionRequest.java` (admin request DTO)
- `EquipmentSuggestion.java` (entity)
- `EquipmentSuggestionRepository.java` (repository)
- `V20260617150000__create_equipment_suggestions.sql` (migration for admin config table)

### Added
- `EquipmentFrequency.java` - projection DTO for frequency ranking results

### Modified

#### `BorrowRequestRepository.java`
Added two new query methods:
1. `findVenueGlobalEquipmentFrequency(venueId, completedStatuses)` - counts how often each equipment was borrowed when ANY user had a booking at this venue (date overlap logic)
2. `findUserEquipmentFrequency(userId, completedStatuses)` - counts how often THIS user borrowed each equipment (any venue)

#### `EquipmentSuggestionService.java`
Simplified interface to single method:
```java
List<SuggestedEquipmentResponse> suggestEquipmentForVenue(Integer venueId, UUID userId)
```

#### `EquipmentSuggestionServiceImpl.java`
Complete rewrite:
- Queries venue-global frequency
- Queries user-specific frequency
- Computes hybrid score: `venueGlobalCount + (userSpecificCount * 0.5)`
- Returns top 10 suggestions sorted by hybrid score
- Only includes equipment with `availableQuantity > 0`
- Generates dynamic reason text: "Borrowed X time(s) at [venue], you've used it Y time(s)"

#### `VenueBookingController.java`
Updated `GET /api/v1/venue-bookings/{venueId}/suggested-equipment`:
- Now accepts `HttpServletRequest` to extract `userId` from JWT
- Passes `userId` to service for personalization boost

#### Migration
Uncommented `V20260617__add_event_name_to_venue_bookings.sql` - adds `event_name` column to `venue_bookings` table (already exists in entity)

## API Usage

**Endpoint:** `GET /api/v1/venue-bookings/{venueId}/suggested-equipment`
**Auth:** Required (JWT)
**Response:**
```json
{
  "data": [
    {
      "equipmentId": "uuid",
      "equipmentName": "Projector",
      "description": "...",
      "imageUrl": "...",
      "categoryName": "Audio/Video",
      "brandName": "Sony",
      "suggestedQuantity": 1,
      "availableQuantity": 5,
      "priority": 12,  // venue-global borrow count
      "reason": "Borrowed 12 time(s) at Room A, you've used it 3 time(s)"
    }
  ]
}
```

## Frontend Integration Flow
1. User creates venue booking → receives `VenueBookingResponse`
2. Frontend calls `GET /venue-bookings/{venueId}/suggested-equipment` with the `venueId`
3. Displays suggestions in popup
4. User clicks equipment → redirects to `POST /api/v1/borrow-requests` with pre-filled equipment items

## Configuration
- `USER_HISTORY_BOOST = 0.5` - multiplier for user-specific frequency
- `MAX_SUGGESTIONS = 10` - limit returned suggestions
- Only counts `BORROWED` and `RETURNED` statuses (ignores `DRAFT`, `PENDING`, `REJECTED`)

## Database Requirements
**Migration needed:** Run Flyway migrations to apply `V20260617__add_event_name_to_venue_bookings.sql`

## Next Steps (Optional Future Enhancements)
- Add time decay (recent borrows weigh more)
- Filter by equipment category (e.g., only suggest AV equipment for conference halls)
- Add minimum frequency threshold (don't suggest equipment borrowed < 3 times)
- Cache suggestions per venue (invalidate on new borrow completion)