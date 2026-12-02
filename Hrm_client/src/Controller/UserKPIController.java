package Controller;

import dto.response.KPISummaryResponse;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import service.KPIClientService;
import util.SessionManager;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

public class UserKPIController {

    // --- Tra cứu KPI tháng / ngày ---
    @FXML private TextField txtMonthYear; // Định dạng yyyy-MM (VD: 2026-12) hoặc yyyy-MM-dd (VD: 2026-12-02)
    @FXML private DatePicker dpKpiDate;   // Tùy chọn: DatePicker chọn ngày trên UserKPI.fxml
    @FXML private Label lblCompletionRate;
    @FXML private Label lblTaskSummary;
    @FXML private Label lblAttendanceSummary;
    @FXML private Label lblBonusAmount;
    @FXML private TextArea txtAiFeedback;

    // --- Bảng lịch sử KPI ---
    @FXML private TableView<KPISummaryResponse> tblKpiHistory;
    @FXML private TableColumn<KPISummaryResponse, String> colMonthYear;
    @FXML private TableColumn<KPISummaryResponse, Double> colCompletionRate;
    @FXML private TableColumn<KPISummaryResponse, Double> colBonusAmount;
    @FXML private TableColumn<KPISummaryResponse, String> colFeedback;

    @FXML private Label lblStatusMessage;

    private final KPIClientService kpiService = new KPIClientService();

    @FXML
    public void initialize() {
        setupHistoryTable();

        if (txtMonthYear != null) {
            txtMonthYear.setText(YearMonth.now().toString());
        }
        if (dpKpiDate != null) {
            dpKpiDate.setValue(LocalDate.now());
        }

        // Bấm chọn 1 dòng trong bảng lịch sử (tháng hoặc ngày) -> tải chi tiết mốc thời gian đó
        if (tblKpiHistory != null) {
            tblKpiHistory.getSelectionModel().selectedItemProperty().addListener((obs, oldSel, newSel) -> {
                if (newSel != null && newSel.getMonthYear() != null) {
                    String period = newSel.getMonthYear();
                    if (txtMonthYear != null) txtMonthYear.setText(period);
                    if (period.length() == 10) {
                        if (dpKpiDate != null) dpKpiDate.setValue(LocalDate.parse(period));
                        fetchDailyKPI(period);
                    } else {
                        loadMonthlyKPI();
                    }
                }
            });
        }

        loadMonthlyKPI();
        loadKPIHistory();
    }

    private void setupHistoryTable() {
        if (colMonthYear != null) colMonthYear.setCellValueFactory(new PropertyValueFactory<>("monthYear"));
        if (colCompletionRate != null) colCompletionRate.setCellValueFactory(new PropertyValueFactory<>("completionRate"));
        if (colBonusAmount != null) colBonusAmount.setCellValueFactory(new PropertyValueFactory<>("bonusAmount"));
        if (colFeedback != null) colFeedback.setCellValueFactory(new PropertyValueFactory<>("aiFeedback"));
    }

    // 1. Tải chi tiết KPI theo tháng (tự động chuyển sang tra cứu ngày nếu nhập yyyy-MM-dd)
    @FXML
    public void loadMonthlyKPI() {
        Long employeeId = SessionManager.getEmployeeId();
        if (employeeId == null) {
            showMessage("Không tìm thấy mã nhân viên trong phiên đăng nhập!", true);
            return;
        }

        String input = (txtMonthYear != null && !txtMonthYear.getText().isBlank())
                ? txtMonthYear.getText().trim()
                : YearMonth.now().toString();

        if (input.length() == 10) {
            fetchDailyKPI(input);
            return;
        }

        new Thread(() -> {
            try {
                KPISummaryResponse res = kpiService.getKPIByEmployeeAndMonth(employeeId, input);
                Platform.runLater(() -> renderKpiSummary(res, "tháng " + input, false));
            } catch (Exception e) {
                Platform.runLater(() -> showMessage(e.getMessage(), true));
            }
        }).start();
    }

    // 2. Tra cứu KPI theo ngày (gắn vào nút "Xem KPI ngày" hoặc DatePicker)
    @FXML
    public void loadDailyKPI() {
        String dateStr = (dpKpiDate != null && dpKpiDate.getValue() != null)
                ? dpKpiDate.getValue().toString()
                : LocalDate.now().toString();
        if (txtMonthYear != null) txtMonthYear.setText(dateStr);
        fetchDailyKPI(dateStr);
    }

    private void fetchDailyKPI(String dateStr) {
        Long employeeId = SessionManager.getEmployeeId();
        if (employeeId == null) {
            showMessage("Không tìm thấy mã nhân viên trong phiên đăng nhập!", true);
            return;
        }

        new Thread(() -> {
            try {
                KPISummaryResponse res = kpiService.getKPIByEmployeeAndDate(employeeId, dateStr);
                Platform.runLater(() -> renderKpiSummary(res, "ngày " + dateStr, true));
            } catch (Exception e) {
                Platform.runLater(() -> showMessage(e.getMessage(), true));
            }
        }).start();
    }

    private void renderKpiSummary(KPISummaryResponse res, String labelTime, boolean isDaily) {
        if (res != null && res.getEmployeeId() != null) {
            if (lblCompletionRate != null) {
                lblCompletionRate.setText(String.format("Điểm / Tỷ lệ KPI: %.1f%%", res.getCompletionRate()));
            }
            if (lblTaskSummary != null) {
                lblTaskSummary.setText("Công việc hoàn thành: " + res.getCompletedTasks() + " / " + res.getTotalTasks());
            }
            if (lblAttendanceSummary != null) {
                String attText = isDaily
                        ? (res.getDaysWorked() > 0 ? "Chấm công: Có mặt | Đi muộn: " + res.getTotalLateMinutes() + " phút" : "Chấm công: Vắng mặt / Chưa điểm danh")
                        : "Ngày đi làm: " + res.getDaysWorked() + " ngày | Đi muộn: " + res.getTotalLateMinutes() + " phút";
                lblAttendanceSummary.setText(attText);
            }
            if (lblBonusAmount != null) {
                double bonus = res.getBonusAmount() != null ? res.getBonusAmount() : 0.0;
                lblBonusAmount.setText(String.format("Thưởng KPI: %,.0f VNĐ", bonus));
            }
            if (txtAiFeedback != null) {
                txtAiFeedback.setText(res.getAiFeedback() != null ? res.getAiFeedback() : "");
            }
            showMessage("Đã tải dữ liệu KPI " + labelTime, false);
        } else {
            if (lblCompletionRate != null) lblCompletionRate.setText("Điểm / Tỷ lệ KPI: Chưa đánh giá");
            if (lblTaskSummary != null) lblTaskSummary.setText("Công việc hoàn thành: --");
            if (lblAttendanceSummary != null) lblAttendanceSummary.setText("Chấm công: --");
            if (lblBonusAmount != null) lblBonusAmount.setText("Thưởng KPI: 0 VNĐ");
            if (txtAiFeedback != null) {
                txtAiFeedback.setText(res != null && res.getAiFeedback() != null
                        ? res.getAiFeedback()
                        : "Chưa có dữ liệu KPI cho " + labelTime);
            }
            showMessage("Chưa có kết quả đánh giá KPI cho " + labelTime + ".", true);
        }
    }

    // 3. Tải lịch sử KPI (gộp cả lịch sử tháng và lịch sử ngày lên bảng)
    @FXML
    public void loadKPIHistory() {
        Long employeeId = SessionManager.getEmployeeId();
        if (employeeId == null) return;

        new Thread(() -> {
            try {
                List<KPISummaryResponse> combined = new ArrayList<>();
                combined.addAll(kpiService.getDailyKPIHistoryByEmployee(employeeId));
                combined.addAll(kpiService.getKPIHistoryByEmployee(employeeId));
                Platform.runLater(() -> {
                    if (tblKpiHistory != null) {
                        tblKpiHistory.setItems(FXCollections.observableArrayList(combined));
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> showMessage("Lỗi tải lịch sử KPI: " + e.getMessage(), true));
            }
        }).start();
    }

    private void showMessage(String msg, boolean isError) {
        if (lblStatusMessage != null) {
            lblStatusMessage.setText(msg);
            lblStatusMessage.setStyle(isError ? "-fx-text-fill: #e74c3c;" : "-fx-text-fill: #27ae60;");
        }
    }
}