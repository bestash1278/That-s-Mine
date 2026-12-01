package com.thatsmine.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.thatsmine.dto.CreateFoundItemRequest;
import com.thatsmine.entity.CampusBuilding;
import com.thatsmine.entity.Category;
import com.thatsmine.entity.StorageLocation;
import com.thatsmine.entity.User;
import com.thatsmine.enums.CustodyType;
import com.thatsmine.enums.UserRole;
import com.thatsmine.repository.CampusBuildingRepository;
import com.thatsmine.repository.CategoryRepository;
import com.thatsmine.repository.StorageLocationRepository;
import com.thatsmine.repository.UserRepository;
import com.thatsmine.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 관리자 장소 삭제: 쓰이지 않는 장소만 지우고, 사용 중이면 409로 이유를 알려 준다. */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
@DisplayName("관리자 건물·보관 장소 삭제")
class AdminPlaceDeleteTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private CampusBuildingRepository campusBuildingRepository;
    @Autowired private StorageLocationRepository storageLocationRepository;
    @Autowired private JwtTokenProvider jwtTokenProvider;

    private String adminBearer;
    private String userBearer;
    private Category clothing;

    @BeforeEach
    void setUp() {
        User admin = userRepository.save(User.builder()
                .email("admin@test.local").passwordHash("x").nickname("관리자").role(UserRole.ADMIN).build());
        User user = userRepository.save(User.builder()
                .email("user@test.local").passwordHash("x").nickname("사용자").role(UserRole.USER).build());
        adminBearer = "Bearer " + jwtTokenProvider.createToken(admin);
        userBearer = "Bearer " + jwtTokenProvider.createToken(user);
        clothing = categoryRepository.save(Category.builder().categoryName("의류·잡화").sortOrder(4).build());
    }

    private CampusBuilding building(String name) {
        return campusBuildingRepository.save(CampusBuilding.builder()
                .buildingName(name).latitude(new BigDecimal("37.5")).longitude(new BigDecimal("127.0")).build());
    }

    private StorageLocation storage(CampusBuilding building, String name) {
        return storageLocationRepository.save(StorageLocation.builder()
                .building(building).storageName(name)
                .latitude(new BigDecimal("37.5")).longitude(new BigDecimal("127.0")).active(true).build());
    }

    private void reportFoundItem(CampusBuilding building, StorageLocation storage) throws Exception {
        CreateFoundItemRequest request = CreateFoundItemRequest.builder()
                .title("검은색 우산")
                .categoryId(clothing.getCategoryId())
                .foundDate(LocalDate.now())
                .foundBuildingId(building.getBuildingId())
                .custodyType(storage == null ? CustodyType.PENDING_HANDOVER : CustodyType.HANDED_OVER)
                .storageId(storage == null ? null : storage.getStorageId())
                .build();
        MockMultipartFile part = new MockMultipartFile("request", "", "application/json", objectMapper.writeValueAsBytes(request));
        mockMvc.perform(multipart("/api/v1/found-items").file(part).header("Authorization", userBearer))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("쓰이지 않는 건물은 삭제된다")
    void deleteUnusedBuilding() throws Exception {
        CampusBuilding b = building("빈 건물");
        mockMvc.perform(delete("/api/v1/admin/campus-buildings/" + b.getBuildingId()).header("Authorization", adminBearer))
                .andExpect(status().isOk());
        assertThat(campusBuildingRepository.findById(b.getBuildingId())).isEmpty();
    }

    @Test
    @DisplayName("보관 장소가 속한 건물은 409")
    void buildingWithStorageIsKept() throws Exception {
        CampusBuilding b = building("학생회관");
        storage(b, "학생회관 관리실");
        mockMvc.perform(delete("/api/v1/admin/campus-buildings/" + b.getBuildingId()).header("Authorization", adminBearer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
        assertThat(campusBuildingRepository.findById(b.getBuildingId())).isPresent();
    }

    @Test
    @DisplayName("습득물의 발견 장소로 쓰인 건물은 409")
    void buildingUsedByFoundItemIsKept() throws Exception {
        CampusBuilding b = building("도서관");
        reportFoundItem(b, null);
        mockMvc.perform(delete("/api/v1/admin/campus-buildings/" + b.getBuildingId()).header("Authorization", adminBearer))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("보관 기록이 없는 보관 장소는 삭제되고, 있으면 409")
    void deleteStorage() throws Exception {
        CampusBuilding b = building("행정관");
        StorageLocation unused = storage(b, "빈 보관함");
        StorageLocation used = storage(b, "학생지원팀");
        reportFoundItem(b, used);

        mockMvc.perform(delete("/api/v1/admin/storage-locations/" + unused.getStorageId()).header("Authorization", adminBearer))
                .andExpect(status().isOk());
        assertThat(storageLocationRepository.findById(unused.getStorageId())).isEmpty();

        mockMvc.perform(delete("/api/v1/admin/storage-locations/" + used.getStorageId()).header("Authorization", adminBearer))
                .andExpect(status().isConflict());
        assertThat(storageLocationRepository.findById(used.getStorageId())).isPresent();
    }

    @Test
    @DisplayName("일반 사용자는 삭제할 수 없다")
    void userCannotDelete() throws Exception {
        CampusBuilding b = building("체육관");
        mockMvc.perform(delete("/api/v1/admin/campus-buildings/" + b.getBuildingId()).header("Authorization", userBearer))
                .andExpect(status().isForbidden());
        assertThat(campusBuildingRepository.findById(b.getBuildingId())).isPresent();
    }
}
