package com.assu.server.domain.student.service;

import com.assu.server.domain.store.entity.enums.StoreCategory;
import com.assu.server.domain.student.dto.StudentHomeResponseDTO;
import com.assu.server.domain.student.dto.StudentProfileResponseDTO;
import com.assu.server.domain.student.dto.StudentResponseDTO;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface StudentService {
    StudentResponseDTO.MyPartnership getMyPartnership(Long studentId, int year, int month);

    StudentResponseDTO.CheckStampResponseDTO getStamp(Long memberId); // 조회

    Page<StudentResponseDTO.UsageDetail> getUnreviewedUsage(Long memberId, Pageable pageable);

    List<StudentResponseDTO.UsablePartnershipDTO> getUsablePartnership(
            Long memberId, Boolean all, StoreCategory storeCategory, Long adminId);

    List<StudentResponseDTO.RecommendCarouselDTO> getRecommendCarouselPartnership(Long memberId);

    void syncUserPapersForAllStudents();

    void syncUserPapersForStudent(Long studentId);

    StudentResponseDTO.CheckStampResponseDTO addStamp(Long id);

    boolean addStampIfNotStampedToday(Long id);

    StudentProfileResponseDTO getStudentProfile(Long memberId);

    StudentHomeResponseDTO getStudentHome(Long memberId);

    Page<StudentResponseDTO.StampEventApplicantDTO> getStampEventApplicants(String eventVersion, Pageable pageable);
}
