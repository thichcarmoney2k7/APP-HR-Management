package repository;

import entity.Candidate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CandidateRepository extends JpaRepository<Candidate, Long> {

    // 1. Tìm ứng viên theo Email (khớp với getCandidateByEmail & screenAndSaveCandidate)
    Optional<Candidate> findByEmail(String email);

    // 2. Lọc danh sách ứng viên theo vị trí ứng tuyển (khớp với getCandidatesByPosition)
    List<Candidate> findByPositionApplied(String positionApplied);

    // 3. Lọc danh sách ứng viên theo trạng thái (khớp với getCandidatesByStatus)
    List<Candidate> findByStatus(String status);

    // 4. Lọc danh sách ứng viên đạt điểm AI từ mức tối thiểu trở lên (khớp với getTopCandidatesByScore)
    List<Candidate> findByAiScoreGreaterThanEqualOrderByAiScoreDesc(Double minScore);


}