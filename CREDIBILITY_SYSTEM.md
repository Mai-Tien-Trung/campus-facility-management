# Credibility System - Baseline Implementation

## Overview
A token-based credibility system for venue bookings where users start with 100 tokens. Penalties are deducted for misbehavior (no-shows, late equipment returns) and automatically restored after expiry.

## Key Features
- **Initial Balance**: Every user starts with 100 credibility tokens
- **Independent Penalties**: Each penalty has its own expiry time
- **Automatic Restoration**: Tokens are returned when penalties expire (scheduler runs every 15 minutes)
- **Audit Trail**: All penalties are tracked with reason, booking reference, and timestamps

## Database Schema

### `users` table
- `credibility_tokens` (INTEGER, default 100): Current token balance

### `venue_booking_penalties` table
- `id` (UUID): Primary key
- `user_id` (UUID): Foreign key to users
- `venue_booking_id` (INTEGER): Optional reference to the booking that caused the penalty
- `tokens_deducted` (INTEGER): How many tokens were deducted
- `reason` (VARCHAR(500)): Why the penalty was applied
- `expires_at` (TIMESTAMP): When tokens should be restored
- `is_restored` (BOOLEAN): Whether tokens have been returned
- `restored_at` (TIMESTAMP): When restoration happened

## Service Usage

### Apply a Penalty
```java
@Autowired
private VenueBookingPenaltyService penaltyService;

// Example: User no-showed at a venue booking
User user = userRepository.findById(userId).orElseThrow();
VenueBooking booking = venueBookingRepository.findById(bookingId).orElseThrow();

// Deduct 20 tokens, penalty expires in 30 days
Instant expiryTime = Instant.now().plus(30, ChronoUnit.DAYS);
penaltyService.applyPenalty(
    user,
    booking,
    20,
    "No-show at Room A on 2026-06-21",
    expiryTime
);
```

### Check Current Credibility
```java
// Get user's current token balance
int tokens = penaltyService.getEffectiveCredibilityTokens(userId);

// Check if user has enough tokens for an action
if (tokens < 50) {
    throw new InsufficientCredibilityException("Need at least 50 tokens");
}
```

### Manual Restoration (if needed)
```java
// Automatic restoration runs every 15 minutes via CredibilityPenaltyScheduler
// To trigger manually:
int restoredCount = penaltyService.restoreExpiredPenalties();
```

## Integration Points for Venue Booking

### 1. When to Apply Penalties
Add penalty logic to your venue booking flow:

**No-Show Detection**:
- After booking end time passes, check if user showed up
- If no-show detected, apply penalty (e.g., 15-25 tokens)

**Late Equipment Return**:
- Track equipment return deadlines
- Apply penalty for late returns (e.g., 10-20 tokens per day late)

**Cancellation Penalties** (if needed):
- Late cancellations (within 24 hours) could have smaller penalties (e.g., 5-10 tokens)

### 2. Booking Validation
Before allowing a booking, check credibility:

```java
int userTokens = penaltyService.getEffectiveCredibilityTokens(userId);

if (userTokens < MINIMUM_TOKENS_REQUIRED) {
    throw new InsufficientCredibilityException(
        "Cannot book venue. Current credibility: " + userTokens + 
        ", required: " + MINIMUM_TOKENS_REQUIRED
    );
}
```

### 3. Suggested Penalty Values
These are examples - adjust based on severity:
- **No-show**: 20-30 tokens (30-90 day expiry)
- **Late equipment return**: 10-15 tokens (14-30 day expiry)
- **Late cancellation**: 5-10 tokens (7-14 day expiry)
- **Damage to equipment**: 25-40 tokens (60-180 day expiry)

## Scheduler Configuration
`CredibilityPenaltyScheduler` runs every 15 minutes:
```java
@Scheduled(cron = "0 */15 * * * *") // Every 15 minutes
```

To change frequency, modify the cron expression in `CredibilityPenaltyScheduler.java`.

## Important Notes

### Token Balance Can Go Negative
The current implementation allows credibility tokens to go below 0 if multiple severe penalties are applied. You may want to:
- Block actions when tokens < 0
- Set a floor (e.g., never go below -50)
- Add validation in `applyPenalty()` to prevent excessive deductions

### Collaborative Project Considerations
This baseline only affects venue booking functionality:
- ✅ User entity: Only added `credibilityTokens` field
- ✅ New tables: Self-contained penalty tracking
- ✅ No changes to existing booking logic (yet)

**Next Steps for Integration**:
1. Add credibility checks to booking creation
2. Implement no-show detection
3. Add equipment return tracking
4. Create admin endpoints to view/manage penalties
5. Add user-facing API to view their penalty history

## API Endpoints (To Be Implemented)
Consider adding these in your controller layer:

```java
GET /api/users/{userId}/credibility - Get current tokens
GET /api/users/{userId}/penalties - List active penalties
GET /api/admin/penalties - Admin view of all penalties
POST /api/admin/penalties/{id}/restore - Manually restore a penalty
```

## Testing
Run the migration to create tables:
```bash
./mvnw flyway:migrate
```

The system is ready to use. Start integrating it into your venue booking workflow where penalties should be applied.