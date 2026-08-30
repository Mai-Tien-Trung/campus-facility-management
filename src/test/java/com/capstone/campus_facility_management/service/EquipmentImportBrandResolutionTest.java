package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.entity.EquipmentBrand;
import com.capstone.campus_facility_management.repository.EquipmentBrandRepository;
import com.capstone.campus_facility_management.service.implement.EquipmentServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EquipmentImportBrandResolutionTest {

    @Test
    void existingBrandIsReusedIgnoringCaseAndWhitespace() {
        EquipmentServiceImpl service = mock(EquipmentServiceImpl.class, CALLS_REAL_METHODS);
        EquipmentBrandRepository repository = mock(EquipmentBrandRepository.class);
        EquipmentBrand samsung = EquipmentBrand.builder().name("Samsung").build();
        samsung.setId(UUID.randomUUID());
        when(repository.findByNameIgnoreCase("SAMSUNG")).thenReturn(Optional.of(samsung));
        ReflectionTestUtils.setField(service, "brandRepository", repository);

        invokeResolve(service, "  SAMSUNG  ", false, new HashMap<>(), new HashMap<>());

        verify(repository).findByNameIgnoreCase("SAMSUNG");
        verify(repository, never()).save(any());
    }

    @Test
    void newBrandIsCreatedOnlyOnceForCaseVariantsInSameImport() {
        EquipmentServiceImpl service = mock(EquipmentServiceImpl.class, CALLS_REAL_METHODS);
        EquipmentBrandRepository repository = mock(EquipmentBrandRepository.class);
        when(repository.findByNameIgnoreCase(any())).thenReturn(Optional.empty());
        when(repository.save(any(EquipmentBrand.class))).thenAnswer(invocation -> {
            EquipmentBrand brand = invocation.getArgument(0);
            brand.setId(UUID.randomUUID());
            return brand;
        });
        ReflectionTestUtils.setField(service, "brandRepository", repository);
        Map<String, EquipmentBrand> created = new HashMap<>();

        invokeResolve(service, "  New   Brand ", false, created, new HashMap<>());
        invokeResolve(service, "new brand", false, created, new HashMap<>());
        invokeResolve(service, "NEW BRAND", false, created, new HashMap<>());

        verify(repository, times(1)).save(any(EquipmentBrand.class));
    }

    @Test
    void previewDoesNotPersistNewBrand() {
        EquipmentServiceImpl service = mock(EquipmentServiceImpl.class, CALLS_REAL_METHODS);
        EquipmentBrandRepository repository = mock(EquipmentBrandRepository.class);
        when(repository.findByNameIgnoreCase(any())).thenReturn(Optional.empty());
        ReflectionTestUtils.setField(service, "brandRepository", repository);

        invokeResolve(service, "New Brand", true, new HashMap<>(), new HashMap<>());

        verify(repository, never()).save(any());
    }

    private void invokeResolve(
            EquipmentServiceImpl service,
            String name,
            boolean preview,
            Map<String, EquipmentBrand> created,
            Map<String, EquipmentBrand> previews) {
        ReflectionTestUtils.invokeMethod(
                service, "resolveImportBrand", name, preview, created, previews);
    }
}
