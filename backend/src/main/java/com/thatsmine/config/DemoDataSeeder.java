package com.thatsmine.config;

import com.thatsmine.entity.User;
import com.thatsmine.enums.UserRole;
import com.thatsmine.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 개발·시연용 초기 데이터 (dev·demo 프로필 전용).
 *
 * - 시연 계정(관리자 1, 사용자 2)만 만든다. 실제 개인정보는 넣지 않는다.
 * - 건물·보관 장소·습득물·분실 신고 같은 위치 데이터는 넣지 않는다.
 *   장소는 관리자가 등록하거나, 이후 공공기관·학교 시설 데이터를 불러와 채운다.
 * - 카테고리와 검색 동의어는 Flyway(V1, V2)가 넣는다.
 */
@Component
@Profile({"dev", "demo"})
@RequiredArgsConstructor
public class DemoDataSeeder {

    public static final String ADMIN_EMAIL = "admin@demo.local";
    public static final String USER1_EMAIL = "user1@demo.local";
    public static final String USER2_EMAIL = "user2@demo.local";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${demo.account-password:demo1234!}")
    private String demoPassword;

    public boolean isSeeded() {
        return userRepository.findByEmail(ADMIN_EMAIL).isPresent();
    }

    /** 시연 계정을 만든다. 호출 전에 기존 사용자가 비어 있어야 한다. */
    public void seedAll() {
        saveUser(ADMIN_EMAIL, "관리자", UserRole.ADMIN);
        saveUser(USER1_EMAIL, "시연사용자1", UserRole.USER);
        saveUser(USER2_EMAIL, "시연사용자2", UserRole.USER);
    }

    private User saveUser(String email, String nickname, UserRole role) {
        return userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(demoPassword))
                .nickname(nickname)
                .role(role)
                .build());
    }
}
