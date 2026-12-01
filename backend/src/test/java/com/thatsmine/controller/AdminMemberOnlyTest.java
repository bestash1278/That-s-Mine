package com.thatsmine.controller;

import com.thatsmine.entity.User;
import com.thatsmine.enums.UserRole;
import com.thatsmine.repository.UserRepository;
import com.thatsmine.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 관리자 계정은 관리 기능만: 습득물 신고·분실 신고·반환 신청은 403 */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Transactional
@DisplayName("관리자는 일반 회원 기능을 쓸 수 없다")
class AdminMemberOnlyTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private JwtTokenProvider jwtTokenProvider;

    private String adminBearer;

    @BeforeEach
    void setUp() {
        User admin = userRepository.save(User.builder()
                .email("admin@test.local").passwordHash("x").nickname("관리자").role(UserRole.ADMIN).build());
        adminBearer = "Bearer " + jwtTokenProvider.createToken(admin);
    }

    private MockMultipartFile emptyRequest() {
        return new MockMultipartFile("request", "", "application/json", "{}".getBytes());
    }

    @Test
    @DisplayName("습득물 신고 403")
    void cannotReportFoundItem() throws Exception {
        mockMvc.perform(multipart("/api/v1/found-items").file(emptyRequest()).header("Authorization", adminBearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("분실 신고 403")
    void cannotReportLost() throws Exception {
        mockMvc.perform(multipart("/api/v1/lost-reports").file(emptyRequest()).header("Authorization", adminBearer))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("반환 신청 403")
    void cannotRequestReturn() throws Exception {
        mockMvc.perform(post("/api/v1/found-items/1/return-requests")
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }
}
