package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.dto.response.EquipmentFrequency;
import com.capstone.campus_facility_management.dto.response.SuggestedEquipmentResponse;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.EquipmentSuggestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class EquipmentSuggestionServiceImpl implements EquipmentSuggestionService {

    private final BorrowRequestRepository borrowRequestRepository;
    private final VenueRepository venueRepository;
    private final EquipmentRepository equipmentRepository;

    private static final double USER_HISTORY_BOOST = 0.5;
    private static final int MAX_SUGGESTIONS = 10;
    private static final List<BorrowStatus> COMPLETED_STATUSES = List.of(
            BorrowStatus.BORROWED,
            BorrowStatus.RETURNED
    );

    @Override
    @Transactional(readOnly = true)
    public List<SuggestedEquipmentResponse> suggestEquipmentForVenue(Integer venueId, UUID userId) {
        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with id: " + venueId));

        // Step 1: Get venue-global equipment frequency
        List<EquipmentFrequency> venueFrequencies = borrowRequestRepository
                .findVenueGlobalEquipmentFrequency(venueId, COMPLETED_STATUSES);

        if (venueFrequencies.isEmpty()) {
            return Collections.emptyList();
        }

        // Step 2: Get user-specific equipment frequency
        List<EquipmentFrequency> userFrequencies = borrowRequestRepository
                .findUserEquipmentFrequency(userId, COMPLETED_STATUSES);

        // Build user frequency map for fast lookup
        Map<UUID, Long> userFrequencyMap = userFrequencies.stream()
                .collect(Collectors.toMap(
                        EquipmentFrequency::getEquipmentId,
                        EquipmentFrequency::getUserSpecificCount
                ));

        // Step 3: Compute hybrid scores
        List<EquipmentFrequency> hybridScores = venueFrequencies.stream()
                .map(vf -> {
                    Long userCount = userFrequencyMap.getOrDefault(vf.getEquipmentId(), 0L);
                    double hybridScore = vf.getVenueGlobalCount() + (userCount * USER_HISTORY_BOOST);
                    vf.setUserSpecificCount(userCount);
                    vf.setHybridScore(hybridScore);
                    return vf;
                })
                .sorted(Comparator.comparingDouble(EquipmentFrequency::getHybridScore).reversed())
                .limit(MAX_SUGGESTIONS)
                .collect(Collectors.toList());

        // Step 4: Load equipment details and map to response
        Set<UUID> equipmentIds = hybridScores.stream()
                .map(EquipmentFrequency::getEquipmentId)
                .collect(Collectors.toSet());

        List<Equipment> equipmentList = equipmentRepository.findAllById(equipmentIds);
        Map<UUID, Equipment> equipmentMap = equipmentList.stream()
                .collect(Collectors.toMap(Equipment::getId, e -> e));

        return hybridScores.stream()
                .map(freq -> {
                    Equipment equipment = equipmentMap.get(freq.getEquipmentId());
                    if (equipment == null) {
                        return null;
                    }
                    return toSuggestedResponse(equipment, freq, venue);
                })
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    private SuggestedEquipmentResponse toSuggestedResponse(
            Equipment equipment,
            EquipmentFrequency frequency,
            Venue venue
    ) {
        String reason = buildReason(frequency, venue);

        return SuggestedEquipmentResponse.builder()
                .equipmentId(equipment.getId())
                .equipmentName(equipment.getName())
                .description(equipment.getDescription())
                .imageUrl(resolveDisplayImageUrl(equipment))
                .categoryName(equipment.getCategory() != null ? equipment.getCategory().getName() : "N/A")
                .brandName(equipment.getBrand() != null ? equipment.getBrand().getName() : "N/A")
                .suggestedQuantity(1)
                .availableQuantity(equipment.getAvailableQuantity())
                .priority(frequency.getVenueGlobalCount().intValue())
                .reason(reason)
                .build();
    }

    private String resolveDisplayImageUrl(Equipment equipment) {
        if (equipment.getImageUrl() != null && !equipment.getImageUrl().isBlank()) {
            return equipment.getImageUrl().trim();
        }
        if (equipment.getCategory() == null
                || equipment.getCategory().getImageUrl() == null
                || equipment.getCategory().getImageUrl().isBlank()) {
            return null;
        }
        return equipment.getCategory().getImageUrl().trim();
    }

    private String buildReason(EquipmentFrequency frequency, Venue venue) {
        long venueCount = frequency.getVenueGlobalCount();
        long userCount = frequency.getUserSpecificCount();

        if (userCount > 0) {
            return String.format("Borrowed %d time(s) at %s, you've used it %d time(s)",
                    venueCount, venue.getName(), userCount);
        } else {
            return String.format("Borrowed %d time(s) at %s", venueCount, venue.getName());
        }
    }
}
