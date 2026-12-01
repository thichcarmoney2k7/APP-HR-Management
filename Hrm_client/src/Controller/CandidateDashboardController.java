package Controller;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import util.SessionManager;
import util.WebcamUtils;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

public class CandidateDashboardController {

    private static final String VIEW_OVERVIEW = "OVERVIEW";
    private static final String VIEW_CV = "Candidate/UserCVScreening.fxml";
    private static final String VIEW_INTERVIEW = "Candidate/UserInterview.fxml";
    private static final String VIEW_RESULT = "Candidate/UserResult.fxml";

    @FXML private BorderPane mainBorderPane;
    @FXML private VBox contentContainer;
    @FXML private VBox overviewView;

    @FXML private Label lblWelcome;
    @FXML private Label lblCurrentPage;

    @FXML private Button btnBack;
    @FXML private Button btnForward;
    @FXML private Button btnNavOverview;
    @FXML private Button btnNavCv;
    @FXML private Button btnNavInterview;
    @FXML private Button btnNavResult;

    private static final String DEFAULT_BTN_STYLE =
            "-fx-background-color: transparent; -fx-text-fill: #f3e8ff; -fx-alignment: CENTER_LEFT; -fx-padding: 11 14; -fx-font-size: 13.5px; -fx-background-radius: 9; -fx-cursor: hand;";
    private static final String ACTIVE_BTN_STYLE =
            "-fx-background-color: linear-gradient(to right, #ec4899, #8b5cf6, #06b6d4); -fx-text-fill: #ffffff; -fx-font-weight: bold; -fx-alignment: CENTER_LEFT; -fx-padding: 11 14; -fx-font-size: 13.5px; -fx-background-radius: 9; -fx-cursor: hand; -fx-effect: dropshadow(gaussian, rgba(236, 72, 153, 0.35), 12, 0, 0, 3);";

    private final Deque<String> backStack = new ArrayDeque<>();
    private final Deque<String> forwardStack = new ArrayDeque<>();
    private String currentView;

    @FXML
    public void initialize() {
        String name = SessionManager.getFullName() != null && !SessionManager.getFullName().isBlank()
                ? SessionManager.getFullName()
                : (SessionManager.getUsername() != null ? SessionManager.getUsername() : "Ứng viên");

        if (lblWelcome != null) {
            lblWelcome.setText(name);
        }

        currentView = VIEW_OVERVIEW;
        if (lblCurrentPage != null) {
            lblCurrentPage.setText(resolveTitle(VIEW_OVERVIEW));
        }
        setActiveButton(VIEW_OVERVIEW);
        updateNavButtons();
    }

    @FXML
    public void showOverview() {
        navigateTo(VIEW_OVERVIEW, resolveTitle(VIEW_OVERVIEW), true);
    }

    @FXML
    public void showCvScreening() {
        navigateTo(VIEW_CV, resolveTitle(VIEW_CV), true);
    }

    @FXML
    public void showInterview() {
        navigateTo(VIEW_INTERVIEW, resolveTitle(VIEW_INTERVIEW), true);
    }

    @FXML
    public void showResult() {
        navigateTo(VIEW_RESULT, resolveTitle(VIEW_RESULT), true);
    }

    @FXML
    public void handleBack() {
        if (backStack.isEmpty()) return;
        if (currentView != null) {
            forwardStack.push(currentView);
        }
        String target = backStack.pop();
        navigateTo(target, resolveTitle(target), false);
    }

    @FXML
    public void handleForward() {
        if (forwardStack.isEmpty()) return;
        if (currentView != null) {
            backStack.push(currentView);
        }
        String target = forwardStack.pop();
        navigateTo(target, resolveTitle(target), false);
    }

    @FXML
    public void handleLogout(ActionEvent event) {
        WebcamUtils.stopCamera();
        SessionManager.clear();
        switchScene(event, "Login/Login.fxml", "AI HRM System - Đăng nhập");
    }

    // Tự động tìm đúng đường dẫn FXML dù cấu hình resource root ở /src/view, /view hay /
    private URL resolveFxmlUrl(String relativePath) {
        String[] prefixes = {"/src/view/", "/view/", "/"};
        for (String prefix : prefixes) {
            URL url = getClass().getResource(prefix + relativePath);
            if (url != null) {
                return url;
            }
        }
        return null;
    }

    private void navigateTo(String targetView, String title, boolean recordHistory) {
        if (targetView.equals(currentView)) return;

        try {
            WebcamUtils.stopCamera();
            Parent viewNode;

            if (VIEW_OVERVIEW.equals(targetView)) {
                if (overviewView == null) return;
                viewNode = overviewView;
            } else {
                URL resource = resolveFxmlUrl(targetView);
                if (resource == null) {
                    System.err.println("Không tìm thấy FXML: " + targetView);
                    return;
                }
                viewNode = FXMLLoader.load(resource);
            }

            if (recordHistory && currentView != null) {
                backStack.push(currentView);
                forwardStack.clear();
            }

            currentView = targetView;
            if (contentContainer != null) {
                contentContainer.getChildren().setAll(viewNode);
            } else if (mainBorderPane != null) {
                mainBorderPane.setCenter(viewNode);
            }
            if (lblCurrentPage != null) {
                lblCurrentPage.setText(title);
            }
            setActiveButton(targetView);
            updateNavButtons();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void setActiveButton(String viewKey) {
        Button active = switch (viewKey) {
            case VIEW_CV -> btnNavCv;
            case VIEW_INTERVIEW -> btnNavInterview;
            case VIEW_RESULT -> btnNavResult;
            default -> btnNavOverview;
        };
        for (Button btn : List.of(btnNavOverview, btnNavCv, btnNavInterview, btnNavResult)) {
            if (btn != null) {
                btn.setStyle(btn == active ? ACTIVE_BTN_STYLE : DEFAULT_BTN_STYLE);
            }
        }
    }

    private void updateNavButtons() {
        if (btnBack != null) btnBack.setDisable(backStack.isEmpty());
        if (btnForward != null) btnForward.setDisable(forwardStack.isEmpty());
    }

    private String resolveTitle(String viewKey) {
        return switch (viewKey) {
            case VIEW_CV -> "Nộp CV & Chấm điểm AI";
            case VIEW_INTERVIEW -> "Phỏng vấn AI";
            case VIEW_RESULT -> "Kết quả tổng & Tuyển dụng";
            default -> "Cổng Ứng viên AI HRM";
        };
    }

    private void switchScene(ActionEvent event, String relativeFxmlPath, String title) {
        try {
            URL url = resolveFxmlUrl(relativeFxmlPath);
            if (url == null) {
                System.err.println("Không tìm thấy FXML: " + relativeFxmlPath);
                return;
            }
            Parent root = FXMLLoader.load(url);
            Stage stage = (Stage) ((Node) event.getSource()).getScene().getWindow();
            stage.setTitle(title);
            stage.setScene(new Scene(root));
            stage.centerOnScreen();
            stage.show();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}