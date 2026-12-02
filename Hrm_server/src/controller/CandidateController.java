package controller;

import dto.request.CVScreenRequest;
import dto.response.CVExtractResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import service.CandidateService;

import java.util.Map;

@RestController
@RequestMapping("/api/candidates")
@CrossOrigin(origins = "*")
public class CandidateController {

    private final CandidateService candidateService;

    public CandidateController(CandidateService candidateService) {
        this.candidateService = candidateService;
    }

    // 1. Nộp CV cho Gemini AI phân tích, chấm điểm và lưu vào DB
    @PostMapping("/screen")
    public ResponseEntity<?> screenCV(@RequestBody CVScreenRequest request) {
        try {
            CVExtractResponse response = candidateService.screenAndSaveCandidate(request);
            // Nếu candidateId == null nghĩa là GeminiService trả về chuỗi lỗi kết nối/API key
            if (response.getCandidateId() == null) {
                return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                        .body(Map.of("success", false, "message", response.getMessage()));
            }
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("success", false, "message", "Lỗi chấm điểm CV: " + e.getMessage()));
        }
    }

    // 2. Lấy danh sách ứng viên (hỗ trợ lọc theo status, position hoặc minScore)
    @GetMapping
    public ResponseEntity<?> getCandidates(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String position,
            @RequestParam(required = false) Double minScore) {
        try {
            if (status != null && !status.isBlank()) {
                return ResponseEntity.ok(candidateService.getCandidatesByStatus(status));
            }
            if (position != null && !position.isBlank()) {
                return ResponseEntity.ok(candidateService.getCandidatesByPosition(position));
            }
            if (minScore != null) {
                return ResponseEntity.ok(candidateService.getTopCandidatesByScore(minScore));
            }
            return ResponseEntity.ok(candidateService.getAllCandidates());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("success", false, "message", "Tham số lọc không hợp lệ: " + e.getMessage()));
        }
    }

    // 3. Lấy chi tiết ứng viên theo ID
    @GetMapping("/{id}")
    public ResponseEntity<?> getCandidateById(@PathVariable Long id) {
        CVExtractResponse response = candidateService.getCandidateById(id);
        if (response.getCandidateId() == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("success", false, "message", response.getMessage()));
        }
        return ResponseEntity.ok(response);
    }

    // 4. Tìm ứng viên theo Email (dùng để load lại hồ sơ khi Candidate đăng nhập)
    @GetMapping("/email")
    public ResponseEntity<?> getCandidateByEmail(@RequestParam String email) {
        CVExtractResponse response = candidateService.getCandidateByEmail(email);
        if (response.getCandidateId() == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("success", false, "message", response.getMessage()));
        }
        return ResponseEntity.ok(response);
    }

    // 5. Lọc danh sách ứng viên theo vị trí ứng tuyển
    @GetMapping("/position")
    public ResponseEntity<?> getCandidatesByPosition(@RequestParam String position) {
        return ResponseEntity.ok(candidateService.getCandidatesByPosition(position));
    }

    // 6. Lọc danh sách ứng viên đạt điểm AI từ mức tối thiểu trở lên
    @GetMapping("/top")
    public ResponseEntity<?> getTopCandidatesByScore(
            @RequestParam(defaultValue = "70.0") Double minScore) {
        return ResponseEntity.ok(candidateService.getTopCandidatesByScore(minScore));
    }

    // 7. Cập nhật trạng thái ứng viên (PENDING, APPROVED, REJECTED, HIRED)
    @PutMapping("/{id}/status")
    public ResponseEntity<?> updateCandidateStatus(
            @PathVariable Long id,
            @RequestParam String status) {
        try {
            CVExtractResponse updated = candidateService.updateCandidateStatus(id, status);
            if (updated.getCandidateId() == null) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(Map.of("success", false, "message", updated.getMessage()));
            }
            return ResponseEntity.ok(updated);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("success", false, "message", "Lỗi cập nhật trạng thái: " + e.getMessage()));
        }
    }

    // 8. Xóa ứng viên theo ID
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteCandidate(@PathVariable Long id) {
        boolean deleted = candidateService.deleteCandidate(id);
        if (deleted) {
            return ResponseEntity.ok(Map.of("success", true, "message", "Xóa ứng viên thành công!"));
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("success", false, "message", "Không tìm thấy ứng viên có ID: " + id));
    }

    @PutMapping("/{id}/schedule")
    public ResponseEntity<?> scheduleInterview(@PathVariable Long id, @RequestParam String time) {
        try {
            return ResponseEntity.ok(candidateService.scheduleInterview(id, time));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
        }
    }
}