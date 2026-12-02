package repository;

import entity.KPI;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface KPIRepository extends JpaRepository<KPI, Long> {
    // 1. Tìm bản ghi KPI của nhân viên theo tháng ("yyyy-MM") HOẶC theo ngày ("yyyy-MM-dd")
    Optional<KPI> findByEmployeeIdAndMonthYear(Long employeeId, String monthYear);

    // 2. Xem lịch sử KPI theo tháng của 1 nhân viên (bỏ qua các bản ghi theo ngày)
    @Query("SELECT k FROM KPI k WHERE k.employee.id = :employeeId AND LENGTH(k.monthYear) = 7 ORDER BY k.monthYear DESC")
    List<KPI> findByEmployeeIdOrderByMonthYearDesc(@Param("employeeId") Long employeeId);

    // 3. Xem lịch sử KPI theo ngày của 1 nhân viên (sắp xếp ngày mới nhất)
    @Query("SELECT k FROM KPI k WHERE k.employee.id = :employeeId AND LENGTH(k.monthYear) = 10 ORDER BY k.monthYear DESC")
    List<KPI> findDailyHistoryByEmployee(@Param("employeeId") Long employeeId);

    // 4. Lấy danh sách KPI của toàn bộ công ty trong 1 tháng hoặc 1 ngày cụ thể
    List<KPI> findByMonthYear(String monthYear);
}