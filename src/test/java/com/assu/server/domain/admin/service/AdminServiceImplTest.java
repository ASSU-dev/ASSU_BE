package com.assu.server.domain.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.assu.server.domain.admin.entity.Admin;
import com.assu.server.domain.admin.repository.AdminRepository;
import com.assu.server.domain.common.entity.enums.Department;
import com.assu.server.domain.common.entity.enums.Major;
import com.assu.server.domain.common.entity.enums.University;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AdminServiceImplTest {

    @InjectMocks
    private AdminServiceImpl adminService;

    @Mock
    private AdminRepository adminRepository;

    @Test
    @DisplayName("학적 정보로 매칭되는 관리자 조회 시 리포지토리에 그대로 위임한다")
    void findMatchingAdmins_DelegatesToRepository() {
        // 1. Given
        Admin matchingAdmin = Admin.builder().id(77L).isPhoneVerified(false).build();
        when(adminRepository.findMatchingAdmins(University.SSU, Department.IT, Major.COMPUTER_SCIENCE))
                .thenReturn(List.of(matchingAdmin));

        // 2. When
        List<Admin> result = adminService.findMatchingAdmins(University.SSU, Department.IT, Major.COMPUTER_SCIENCE);

        // 3. Then
        assertEquals(1, result.size());
        assertEquals(77L, result.get(0).getId());
        verify(adminRepository, times(1)).findMatchingAdmins(University.SSU, Department.IT, Major.COMPUTER_SCIENCE);
    }
}
