package Controller;

import dto.request.CVScreenRequest;
import dto.response.CVExtractResponse;
import dto.response.InterviewResponse;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.Duration;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import service.CandidateClientService;
import service.InterviewClientService;
import util.SessionManager;
import util.WebcamUtils;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class UserInterviewController {

    // --- Khu vực Nộp CV cho AI chấm điểm ---
    @FXML private TextField txtFullName;
    @FXML private TextField txtEmail;
    @FXML private TextField txtPhone;
    @FXML private TextField txtPositionApplied;
    @FXML private TextField txtYearsOfExperience;
    @FXML private TextArea txtCvContent;
    @FXML private Button btnSubmitCV;
    @FXML private Button btnChooseCvFile;
    @FXML private Label lblSelectedFileName;

    // --- Khu vực Kết quả chấm CV ---
    @FXML private Label lblAiScore;
    @FXML private Label lblCandidateStatus;
    @FXML private TextArea txtAiFeedback;

    @FXML private Label lblCvScore;
    @FXML private Label lblPositionInfo;
    @FXML private Label lblInterviewScore;
    @FXML private Label lblOverallStatus;
    @FXML private Label lblStatusHint;
    @FXML private Label lblStatus;

    // --- Khu vực Đặt lịch & Phỏng vấn AI ---
    @FXML private DatePicker dpInterviewDate;
    @FXML private ComboBox<String> cboInterviewTime;
    @FXML private Button btnBookSchedule;
    @FXML private Label lblScheduledInfo;
    @FXML private Label lblCountdownTimer;

    @FXML private ImageView imgWebcam;
    @FXML private Button btnStartInterview;
    @FXML private TextArea txtInterviewQuestions;
    @FXML private TextArea txtCandidateAnswers;
    @FXML private Button btnSubmitInterview;
    @FXML private Label lblStatusMessage;

    private boolean isInterviewInProgress = false;
    private int tabSwitchCount = 0;
    private ChangeListener<Boolean> windowFocusListener;
    private Timeline interviewTimer;
    private int remainingSeconds = 45 * 60;
    private int currentDurationMinutes = 45;

    private LocalDateTime scheduledInterviewDateTime;
    private Timeline scheduleWaitTimer;

    private final CandidateClientService candidateService = new CandidateClientService();
    private final InterviewClientService interviewService = new InterviewClientService();
    private Long currentCandidateId;

    public boolean isInterviewInProgress() {
        return isInterviewInProgress;
    }

    @FXML
    public void initialize() {
        if (txtFullName != null && SessionManager.getFullName() != null) {
            txtFullName.setText(SessionManager.getFullName());
        }
        if (txtEmail != null && SessionManager.getUsername() != null) {
            txtEmail.setText(SessionManager.getUsername());
            txtEmail.setEditable(false);
        }
        if (txtInterviewQuestions != null) {
            txtInterviewQuestions.setEditable(false);
        }
        if (btnStartInterview != null) {
            btnStartInterview.setDisable(true);
        }
        if (btnSubmitInterview != null) {
            btnSubmitInterview.setDisable(true);
        }
        if (btnBookSchedule != null) {
            btnBookSchedule.setDisable(true);
        }
        if (dpInterviewDate != null) {
            dpInterviewDate.setValue(LocalDate.now());
            // Không cho chọn ngày trong quá khứ
            dpInterviewDate.setDayCellFactory(picker -> new DateCell() {
                @Override
                public void updateItem(LocalDate date, boolean empty) {
                    super.updateItem(date, empty);
                    setDisable(empty || date.isBefore(LocalDate.now()));
                }
            });
        }
        if (cboInterviewTime != null) {
            cboInterviewTime.setItems(FXCollections.observableArrayList(
                    "08:00", "08:30", "09:00", "09:30", "10:00", "10:30",
                    "13:30", "14:00", "14:30", "15:00", "15:30", "16:00",
                    "19:00", "19:30", "20:00", "20:30", "21:00"
            ));
        }

        // Khôi phục hồ sơ, lịch hẹn, điểm CV & bộ câu hỏi cũ nếu ứng viên đã từng thao tác trước đó
        loadExistingCandidateProfile();
    }

    // Bước 1: Ứng viên gửi CV cho Gemini AI phân tích & chấm điểm
    @FXML
    public void handleSubmitCV() {
        String fullName = (txtFullName != null) ? txtFullName.getText().trim() : SessionManager.getFullName();
        String email = (txtEmail != null && !txtEmail.getText().isBlank())
                ? txtEmail.getText().trim()
                : SessionManager.getUsername();
        String phone = (txtPhone != null) ? txtPhone.getText().trim() : "";
        String position = (txtPositionApplied != null) ? txtPositionApplied.getText().trim() : "";
        String cvText = (txtCvContent != null) ? txtCvContent.getText().trim() : "";

        if (position.isEmpty() || cvText.isEmpty()) {
            showMessage("Vui lòng nhập Vị trí ứng tuyển và Nội dung CV!", true);
            return;
        }

        int yearsExp = 0;
        if (txtYearsOfExperience != null && !txtYearsOfExperience.getText().trim().isEmpty()) {
            try {
                yearsExp = Integer.parseInt(txtYearsOfExperience.getText().trim());
            } catch (NumberFormatException e) {
                showMessage("Số năm kinh nghiệm phải là số nguyên!", true);
                return;
            }
        }

        CVScreenRequest request = new CVScreenRequest();
        request.setFullName(fullName);
        request.setEmail(email);
        request.setPhone(phone);
        request.setPositionApplied(position);
        request.setYearsOfExperience(yearsExp);
        request.setCvText(cvText);

        if (btnSubmitCV != null) btnSubmitCV.setDisable(true);
        showMessage("Gemini AI đang phân tích và chấm điểm CV của bạn...", false);

        new Thread(() -> {
            try {
                CVExtractResponse res = candidateService.screenCV(request);
                this.currentCandidateId = res.getCandidateId();

                Platform.runLater(() -> {
                    if (btnSubmitCV != null) btnSubmitCV.setDisable(false);
                    if (lblAiScore != null) {
                        lblAiScore.setText("Điểm CV: " + res.getAiScore() + " / 100");
                    }
                    if (lblCandidateStatus != null) {
                        lblCandidateStatus.setText("Trạng thái: " + res.getStatus());
                    }
                    if (txtAiFeedback != null) {
                        txtAiFeedback.setText(res.getAiFeedback());
                    }

                    boolean isApproved = "APPROVED".equalsIgnoreCase(res.getStatus());
                    if (btnBookSchedule != null) {
                        btnBookSchedule.setDisable(!isApproved);
                    }

                    if (isApproved) {
                        showMessage("Chúc mừng! CV đạt yêu cầu. Hãy chọn ngày & giờ để Đặt lịch phỏng vấn!", false);
                    } else {
                        showMessage("CV chưa đạt điểm chuẩn để vào vòng phỏng vấn. Bạn có thể chỉnh sửa và nộp lại.", true);
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    if (btnSubmitCV != null) btnSubmitCV.setDisable(false);
                    showMessage(e.getMessage(), true);
                });
            }
        }).start();
    }

    // Bước 2: Lấy/Sinh bộ 5 câu hỏi phỏng vấn AI, bật camera giám sát, đếm ngược 45p & chống chuyển tab
    @FXML
    public void handleStartInterview() {
        if (scheduledInterviewDateTime == null || LocalDateTime.now().isBefore(scheduledInterviewDateTime)) {
            showMessage("Chưa đến giờ hẹn phỏng vấn! Vui lòng đợi đến đúng thời gian đã đặt.", true);
            return;
        }
        if (currentCandidateId == null) {
            showMessage("Chưa xác định được mã hồ sơ ứng viên!", true);
            return;
        }

        if (btnStartInterview != null) btnStartInterview.setDisable(true);
        if (btnBookSchedule != null) btnBookSchedule.setDisable(true);
        showMessage("Đang tải bộ câu hỏi phỏng vấn từ Gemini AI...", false);

        if (imgWebcam != null) {
            try {
                WebcamUtils.startCamera(imgWebcam);
            } catch (Exception ignored) {
            }
        }


        new Thread(() -> {
            try {
                InterviewResponse res = interviewService.getOrCreateInterviewQuestions(currentCandidateId);
                Platform.runLater(() -> {
                    if (res != null && res.getGeneratedQuestions() != null) {
                        if (txtInterviewQuestions != null) {
                            txtInterviewQuestions.setText(res.getGeneratedQuestions());
                        }
                        if (btnSubmitInterview != null) {
                            btnSubmitInterview.setDisable(false);
                        }
                        if (txtInterviewQuestions != null) {
                            txtInterviewQuestions.setText(res.getGeneratedQuestions());
                        }
                        if (txtCandidateAnswers != null) {
                            txtCandidateAnswers.setEditable(true);
                            txtCandidateAnswers.requestFocus(); // Đưa con trỏ chuột vào sẵn ô trả lời để gõ ngay
                        }
                        if (btnSubmitInterview != null) {
                            btnSubmitInterview.setDisable(false);
                        }
                        startAntiCheatMonitor();
                        startInterviewCountdown(currentDurationMinutes);
                        showMessage("Đã sẵn sàng! Bạn có " + currentDurationMinutes + " phút làm bài. Camera & giám sát màn hình đang bật.", false);
                    } else {
                        WebcamUtils.stopCamera();
                        if (btnStartInterview != null) btnStartInterview.setDisable(false);
                        if (btnBookSchedule != null) btnBookSchedule.setDisable(false);
                        showMessage(res != null ? res.getMessage() : "Không lấy được câu hỏi phỏng vấn!", true);
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    WebcamUtils.stopCamera();
                    if (btnStartInterview != null) btnStartInterview.setDisable(false);
                    if (btnBookSchedule != null) btnBookSchedule.setDisable(false);
                    showMessage(e.getMessage(), true);
                });
            }
        }).start();
    }

    // Bước 3: Nộp câu trả lời (kèm nhật ký giám sát) để Gemini AI chấm điểm vòng phỏng vấn
    @FXML
    public void handleSubmitInterview() {
        if (currentCandidateId == null) {
            showMessage("Chưa xác định được mã hồ sơ ứng viên!", true);
            return;
        }
        if (txtCandidateAnswers != null) {
            txtCandidateAnswers.setEditable(false);
        }

        String answers = (txtCandidateAnswers != null) ? txtCandidateAnswers.getText().trim() : "";
        if (answers.isEmpty()) {
            showMessage("Vui lòng nhập câu trả lời phỏng vấn trước khi nộp bài!", true);
            return;
        }

        int finalTabSwitches = tabSwitchCount;
        stopAntiCheatMonitor();
        if (interviewTimer != null) {
            interviewTimer.stop();
        }

        String monitoredAnswers = answers
                + "\n\n[NHẬT KÝ GIÁM SÁT HỆ THỐNG: Ứng viên đã chuyển/thoát khỏi màn hình phỏng vấn "
                + finalTabSwitches + " lần trong quá trình làm bài.]";

        if (btnSubmitInterview != null) btnSubmitInterview.setDisable(true);
        showMessage("Gemini AI đang chấm điểm bài phỏng vấn của bạn...", false);

        new Thread(() -> {
            try {
                InterviewResponse res = interviewService.evaluateInterview(currentCandidateId, monitoredAnswers);
                Platform.runLater(() -> {
                    WebcamUtils.stopCamera();
                    String resultMsg = (res != null && res.getMessage() != null) ? res.getMessage() : "";
                    boolean isPassed = resultMsg.startsWith("ĐẠT PHỎNG VẤN");

                    if (txtAiFeedback != null) {
                        txtAiFeedback.setText(resultMsg);
                    }
                    if (lblCandidateStatus != null) {
                        lblCandidateStatus.setText(isPassed ? "Trạng thái: APPROVED (Chờ tuyển dụng)" : "Trạng thái: REJECTED");
                    }

                    if (isPassed) {
                        showMessage("Chúc mừng bạn đã ĐẠT vòng phỏng vấn AI! Vui lòng chờ Manager xác nhận tuyển dụng để mở khóa tính năng Nhân viên.", false);
                    } else {
                        showMessage("Rất tiếc, bài phỏng vấn của bạn chưa đạt điểm chuẩn.", true);
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    if (btnSubmitInterview != null) btnSubmitInterview.setDisable(false);
                    showMessage(e.getMessage(), true);
                });
            }
        }).start();
    }

    private void loadExistingCandidateProfile() {
        String email = SessionManager.getUsername();
        if (email == null || email.isBlank()) return;

        new Thread(() -> {
            try {
                CVExtractResponse existing = candidateService.getCandidateByEmail(email);
                if (existing != null) {
                    this.currentCandidateId = existing.getCandidateId();
                    if (existing.getInterviewDurationMinutes() != null && existing.getInterviewDurationMinutes() > 0) {
                        this.currentDurationMinutes = existing.getInterviewDurationMinutes();
                    }

                    Platform.runLater(() -> {
                        if (txtPhone != null && existing.getPhone() != null) {
                            txtPhone.setText(existing.getPhone());
                        }
                        if (txtPositionApplied != null && existing.getPositionApplied() != null) {
                            txtPositionApplied.setText(existing.getPositionApplied());
                        }
                        if (txtYearsOfExperience != null && existing.getYearsOfExperience() != null) {
                            txtYearsOfExperience.setText(String.valueOf(existing.getYearsOfExperience()));
                        }

                        if (lblPositionInfo != null) {
                            String pos = (existing.getPositionApplied() != null && !existing.getPositionApplied().isBlank())
                                    ? existing.getPositionApplied() : "Chưa đăng ký";
                            lblPositionInfo.setText("Vị trí: " + pos);
                        }

                        if (lblCountdownTimer != null && !isInterviewInProgress) {
                            lblCountdownTimer.setText(String.format("⏱ Thời gian còn lại: %02d:00", currentDurationMinutes));
                        }

                        String status = existing.getStatus() != null ? existing.getStatus() : "PENDING";
                        boolean isHired = "HIRED".equalsIgnoreCase(status);
                        boolean isApproved = "APPROVED".equalsIgnoreCase(status);

                        if (existing.getAiScore() != null) {
                            String feedback = existing.getAiFeedback() != null ? existing.getAiFeedback() : "";
                            boolean hasInterviewResult = feedback.contains("--- KẾT QUẢ PHỎNG VẤN AI ---");

                            // Bóc tách điểm CV từ phần đầu aiFeedback (nếu đã phỏng vấn), còn chưa phỏng vấn thì chính là existing.getAiScore()
                            Double cvScore = hasInterviewResult ? extractCvScoreFromFeedback(feedback) : existing.getAiScore();
                            if (cvScore == null) cvScore = existing.getAiScore();

                            // Chỉ có điểm phỏng vấn khi đã có mục "--- KẾT QUẢ PHỎNG VẤN AI ---"
                            Double interviewScore = hasInterviewResult ? existing.getAiScore() : null;

                            if (lblAiScore != null) {
                                lblAiScore.setText(hasInterviewResult
                                        ? "Điểm Phỏng vấn: " + interviewScore + " / 100"
                                        : "Điểm CV: " + cvScore + " / 100");
                            }
                            if (lblCvScore != null) {
                                lblCvScore.setText(cvScore + " / 100");
                            }
                            if (lblInterviewScore != null) {
                                lblInterviewScore.setText(interviewScore != null ? (interviewScore + " / 100") : "Chưa phỏng vấn");
                            }
                            if (lblCandidateStatus != null) {
                                lblCandidateStatus.setText("Trạng thái: " + status);
                            }
                            if (lblOverallStatus != null) {
                                lblOverallStatus.setText(status);
                            }
                            if (lblStatusHint != null) {
                                lblStatusHint.setText(switch (status.toUpperCase()) {
                                    case "HIRED" -> "Chúc mừng! Bạn đã được tuyển dụng chính thức.";
                                    case "APPROVED" -> "Hồ sơ đạt chuẩn! Sẵn sàng phỏng vấn / chờ duyệt.";
                                    case "REJECTED" -> "Hồ sơ chưa đạt điểm chuẩn yêu cầu.";
                                    default -> "Chờ hoàn tất các vòng đánh giá AI.";
                                });
                            }
                            if (txtAiFeedback != null && existing.getAiFeedback() != null) {
                                txtAiFeedback.setText(existing.getAiFeedback());
                            }
                            if (btnSubmitCV != null) {
                                btnSubmitCV.setDisable(isHired);
                            }
                        }

                        // Parse thời gian hẹn phỏng vấn (nếu có)
                        String scheduledStr = existing.getScheduledInterviewTime();
                        boolean hasSchedule = (scheduledStr != null && !scheduledStr.isBlank());
                        if (hasSchedule) {
                            try {
                                this.scheduledInterviewDateTime = LocalDateTime.parse(
                                        scheduledStr.replace("T", " "),
                                        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                                );
                                if (dpInterviewDate != null) {
                                    dpInterviewDate.setValue(this.scheduledInterviewDateTime.toLocalDate());
                                }
                                if (cboInterviewTime != null) {
                                    cboInterviewTime.setValue(this.scheduledInterviewDateTime.format(DateTimeFormatter.ofPattern("HH:mm")));
                                }
                            } catch (Exception ignored) {
                                this.scheduledInterviewDateTime = null;
                                hasSchedule = false;
                            }
                        } else {
                            this.scheduledInterviewDateTime = null;
                            if (lblScheduledInfo != null) {
                                lblScheduledInfo.setText(isApproved
                                        ? "Vui lòng chọn ngày/giờ và bấm 'Xác nhận đặt lịch' để mở khóa phỏng vấn."
                                        : "Chưa đủ điều kiện đặt lịch (Cần CV đạt APPROVED).");
                                lblScheduledInfo.setStyle("-fx-font-weight: bold; -fx-text-fill: #475569; -fx-font-size: 12.5px;");
                            }
                        }

                        // Khóa cụm đặt lịch nếu chưa APPROVED, đã chốt lịch rồi, hoặc đang thi
                        boolean lockScheduleControls = !isApproved || hasSchedule || isInterviewInProgress;
                        if (dpInterviewDate != null) dpInterviewDate.setDisable(lockScheduleControls);
                        if (cboInterviewTime != null) cboInterviewTime.setDisable(lockScheduleControls);
                        if (btnBookSchedule != null) {
                            btnBookSchedule.setDisable(lockScheduleControls);
                            btnBookSchedule.setText(hasSchedule ? "✓ Đã chốt lịch" : "✓ Xác nhận đặt lịch");
                        }

                        if (existing.getInterviewQuestions() != null && !existing.getInterviewQuestions().isBlank()) {
                            if (txtInterviewQuestions != null) {
                                txtInterviewQuestions.setText(existing.getInterviewQuestions());
                            }
                        }

                        // Đồng bộ trạng thái khóa/mở của nút Bắt đầu, nút Nộp bài và ô trả lời
                        updateInterviewLockState(isApproved);

                        showMessage("Đã cập nhật dữ liệu mới nhất!", false);
                    });
                }
            } catch (Exception e) {
                Platform.runLater(() -> showMessage("Không tải được dữ liệu: " + e.getMessage(), true));
            }
        }).start();
    }

    private void showMessage(String msg, boolean isError) {
        String style = isError ? "-fx-text-fill: #e74c3c; -fx-font-weight: bold;" : "-fx-text-fill: #27ae60; -fx-font-weight: bold;";
        if (lblStatusMessage != null) {
            lblStatusMessage.setText(msg);
            lblStatusMessage.setStyle(style);
        }
        if (lblStatus != null) {
            lblStatus.setText(msg);
            lblStatus.setStyle(style);
        }
    }

    @FXML
    public void handleRefresh() {
        showMessage("Đang tải lại kết quả mới nhất từ hệ thống...", false);
        loadExistingCandidateProfile();
    }

    @FXML
    public void handleChooseCvFile() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Chọn file CV của bạn");
        fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Hồ sơ CV (*.pdf, *.docx, *.txt)", "*.pdf", "*.docx", "*.txt"),
                new FileChooser.ExtensionFilter("Tất cả file", "*.*")
        );

        File selectedFile = fileChooser.showOpenDialog(btnChooseCvFile.getScene().getWindow());
        if (selectedFile == null) return;

        if (lblSelectedFileName != null) {
            lblSelectedFileName.setText(selectedFile.getName());
            lblSelectedFileName.setStyle("-fx-text-fill: #0369a1; -fx-font-weight: bold;");
        }
        showMessage("Đang đọc nội dung từ file " + selectedFile.getName() + "...", false);

        new Thread(() -> {
            try {
                String extractedText = extractTextFromFile(selectedFile);
                Platform.runLater(() -> {
                    if (extractedText == null || extractedText.isBlank()) {
                        showMessage("Không trích xuất được chữ từ file này (file ảnh scan hoặc rỗng). Hãy chọn file khác!", true);
                    } else {
                        if (txtCvContent != null) {
                            txtCvContent.setText(extractedText.trim());
                        }
                        showMessage("Đã tải nội dung CV từ file thành công! Kiểm tra lại thông tin và bấm 'Nộp CV cho AI chấm điểm'.", false);
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> showMessage("Lỗi đọc file CV: " + e.getMessage(), true));
            }
        }).start();
    }

    private String extractTextFromFile(File file) throws Exception {
        String name = file.getName().toLowerCase();
        if (name.endsWith(".pdf")) {
            try (PDDocument document = Loader.loadPDF(file)) {
                PDFTextStripper stripper = new PDFTextStripper();
                return stripper.getText(document);
            }
        } else if (name.endsWith(".docx")) {
            try (FileInputStream fis = new FileInputStream(file);
                 XWPFDocument doc = new XWPFDocument(fis);
                 XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
                return extractor.getText();
            }
        } else {
            return Files.readString(file.toPath(), StandardCharsets.UTF_8);
        }
    }

    // Bắt đầu theo dõi khi ứng viên bấm "Bắt đầu phỏng vấn AI"
    private void startAntiCheatMonitor() {
        isInterviewInProgress = true;
        tabSwitchCount = 0;

        Window window = getCurrentWindow();
        if (window != null) {
            if (windowFocusListener != null) {
                window.focusedProperty().removeListener(windowFocusListener);
            }

            windowFocusListener = (obs, wasFocused, isNowFocused) -> {
                if (isInterviewInProgress && !isNowFocused) {
                    tabSwitchCount++;
                    Platform.runLater(() -> {
                        String warning = "⚠️ CẢNH BÁO GIAN LẬN (Lần " + tabSwitchCount
                                + "): Phát hiện bạn vừa rời khỏi màn hình phỏng vấn! Hành vi này sẽ được gửi cho AI & Hội đồng tuyển dụng.";
                        showMessage(warning, true);
                    });
                }
            };

            window.focusedProperty().addListener(windowFocusListener);
        }
    }

    // Dừng theo dõi khi ứng viên bấm "Nộp bài phỏng vấn" hoặc rời trang
    public void stopAntiCheatMonitor() {
        isInterviewInProgress = false;
        if (interviewTimer != null) {
            interviewTimer.stop();
        }
        Window window = getCurrentWindow();
        if (windowFocusListener != null && window != null) {
            window.focusedProperty().removeListener(windowFocusListener);
        }
    }

    private Window getCurrentWindow() {
        if (btnStartInterview != null && btnStartInterview.getScene() != null) {
            return btnStartInterview.getScene().getWindow();
        }
        if (btnSubmitInterview != null && btnSubmitInterview.getScene() != null) {
            return btnSubmitInterview.getScene().getWindow();
        }
        return null;
    }



    private void startInterviewCountdown(int minutes) {
        remainingSeconds = (minutes > 0 ? minutes : 45) * 60;
        if (interviewTimer != null) interviewTimer.stop();

        interviewTimer = new Timeline(
                new KeyFrame(Duration.seconds(1), e -> {
                    remainingSeconds--;
                    int mins = remainingSeconds / 60;
                    int secs = remainingSeconds % 60;
                    if (lblCountdownTimer != null) {
                        lblCountdownTimer.setText(String.format("⏱ Thời gian còn lại: %02d:%02d", mins, secs));
                        if (remainingSeconds <= 300) {
                            lblCountdownTimer.setStyle("-fx-text-fill: #ef4444; -fx-font-weight: bold; -fx-font-size: 13.5px;");
                        }
                    }
                    if (remainingSeconds <= 0) {
                        interviewTimer.stop();
                        showMessage("⏰ Đã hết 45 phút làm bài! Hệ thống tự động nộp bài phỏng vấn...", true);
                        if (txtCandidateAnswers != null && txtCandidateAnswers.getText().trim().isEmpty()) {
                            txtCandidateAnswers.setText("[Ứng viên không kịp nhập câu trả lời trước khi hết 45 phút]");
                        }
                        handleSubmitInterview();
                    }
                })
        );
        interviewTimer.setCycleCount(Animation.INDEFINITE);
        interviewTimer.play();
    }
    private void updateInterviewLockState(boolean isApproved) {
        if (scheduleWaitTimer != null) {
            scheduleWaitTimer.stop();
        }

        // Nếu đang trong phiên làm bài thì giữ mở nút Nộp bài và khóa nút Bắt đầu
        if (isInterviewInProgress) {
            if (btnStartInterview != null) btnStartInterview.setDisable(true);
            if (btnSubmitInterview != null) btnSubmitInterview.setDisable(false);
            if (txtCandidateAnswers != null) txtCandidateAnswers.setEditable(true);
            return;
        }

        // Mặc định luôn khóa nút Nộp bài & ô nhập đáp án khi chưa bấm Bắt đầu
        if (btnSubmitInterview != null) btnSubmitInterview.setDisable(true);
        if (txtCandidateAnswers != null) txtCandidateAnswers.setEditable(false);

        if (!isApproved || scheduledInterviewDateTime == null) {
            if (btnStartInterview != null) btnStartInterview.setDisable(true);
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        if (!now.isBefore(scheduledInterviewDateTime)) {
            // Đã tới hoặc qua giờ hẹn -> Mở khóa nút Bắt đầu phỏng vấn
            if (btnStartInterview != null) btnStartInterview.setDisable(false);
            if (lblScheduledInfo != null) {
                lblScheduledInfo.setText("Lịch hẹn: " + scheduledInterviewDateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                        + " (Đã tới giờ — Bấm 'Bắt đầu phỏng vấn AI' để vào thi!)");
                lblScheduledInfo.setStyle("-fx-font-weight: bold; -fx-text-fill: #16a34a; -fx-font-size: 12.5px;");
            }
        } else {
            // Chưa tới giờ hẹn -> Khóa chặt nút Bắt đầu & chạy bộ đếm chờ tự mở khóa
            if (btnStartInterview != null) btnStartInterview.setDisable(true);
            scheduleWaitTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
                LocalDateTime current = LocalDateTime.now();
                if (!current.isBefore(scheduledInterviewDateTime)) {
                    scheduleWaitTimer.stop();
                    updateInterviewLockState(true);
                    showMessage("🔔 Đã đến giờ hẹn phỏng vấn! Bạn có thể bấm 'Bắt đầu phỏng vấn AI' ngay bây giờ.", false);
                } else {
                    long secondsLeft = java.time.Duration.between(current, scheduledInterviewDateTime).getSeconds();
                    long h = secondsLeft / 3600;
                    long m = (secondsLeft % 3600) / 60;
                    long s = secondsLeft % 60;
                    if (lblScheduledInfo != null) {
                        lblScheduledInfo.setText(String.format("Lịch hẹn: %s (Mở khóa sau %02d:%02d:%02d)",
                                scheduledInterviewDateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")), h, m, s));
                        lblScheduledInfo.setStyle("-fx-font-weight: bold; -fx-text-fill: #d97706; -fx-font-size: 12.5px;");
                    }
                }
            }));
            scheduleWaitTimer.setCycleCount(Animation.INDEFINITE);
            scheduleWaitTimer.play();
        }
    }
    @FXML
    public void handleBookSchedule() {
        if (currentCandidateId == null) {
            showMessage("Chưa xác định được mã hồ sơ ứng viên!", true);
            return;
        }
        if (dpInterviewDate == null || dpInterviewDate.getValue() == null
                || cboInterviewTime == null || cboInterviewTime.getValue() == null) {
            showMessage("Vui lòng chọn đầy đủ Ngày và Giờ phỏng vấn!", true);
            return;
        }

        String isoTime = dpInterviewDate.getValue() + "T" + cboInterviewTime.getValue();
        if (btnBookSchedule != null) btnBookSchedule.setDisable(true);
        if (dpInterviewDate != null) dpInterviewDate.setDisable(true);
        if (cboInterviewTime != null) cboInterviewTime.setDisable(true);
        showMessage("Đang lưu lịch hẹn phỏng vấn...", false);

        new Thread(() -> {
            try {
                CVExtractResponse res = candidateService.scheduleInterview(currentCandidateId, isoTime);
                Platform.runLater(() -> {
                    // Khóa vĩnh viễn cụm đặt lịch sau khi chốt thành công
                    if (dpInterviewDate != null) dpInterviewDate.setDisable(true);
                    if (cboInterviewTime != null) cboInterviewTime.setDisable(true);
                    if (btnBookSchedule != null) {
                        btnBookSchedule.setDisable(true);
                        btnBookSchedule.setText("✓ Đã chốt lịch");
                    }
                    showMessage(res.getMessage(), false);
                    loadExistingCandidateProfile();
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    // Nếu đặt lịch lỗi (ví dụ chọn giờ quá khứ) thì mở lại để ứng viên chọn lại
                    if (dpInterviewDate != null) dpInterviewDate.setDisable(false);
                    if (cboInterviewTime != null) cboInterviewTime.setDisable(false);
                    if (btnBookSchedule != null) btnBookSchedule.setDisable(false);
                    showMessage(e.getMessage(), true);
                });
            }
        }).start();
    }
    private Double extractCvScoreFromFeedback(String feedback) {
        try {
            if (feedback != null && feedback.contains("ĐIỂM:")) {
                // Lấy phần đánh giá CV trước dòng "--- KẾT QUẢ PHỎNG VẤN AI ---"
                String cvPart = feedback.split("--- KẾT QUẢ PHỎNG VẤN AI ---")[0];
                String scoreLine = cvPart.split("ĐIỂM:")[1].split("\n")[0].trim();
                String cleaned = scoreLine.replaceAll("[^0-9.]", "");
                if (!cleaned.isEmpty()) {
                    return Double.parseDouble(cleaned);
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
