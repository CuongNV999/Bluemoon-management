package com.bluemoon.controller.module2_household;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.dao.module2_household.HouseholdDAO;
import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module1_auth.User;
import com.bluemoon.model.module2_household.Household;
import com.bluemoon.model.module2_household.HouseholdMember;
import com.bluemoon.service.module2_household.HouseholdService;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.HouseholdPdfExporter;
import com.bluemoon.util.PasswordUtils;
import com.bluemoon.util.SensitiveDataUtils;
import com.bluemoon.util.SessionManager;
import com.bluemoon.util.TableColumnUtils;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class HouseholdDetailDialogController {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML private Label lblHouseholdCode;
    @FXML private Label lblRoomNumber;
    @FXML private Label lblOwnerName;
    @FXML private Label lblDateAndStatus;

    @FXML private TableView<HouseholdMember> tableMembers;
    @FXML private TableColumn<HouseholdMember, String> colFullName;
    @FXML private TableColumn<HouseholdMember, LocalDate> colDob;
    @FXML private TableColumn<HouseholdMember, String> colGender;
    @FXML private TableColumn<HouseholdMember, String> colIdCard;
    @FXML private TableColumn<HouseholdMember, String> colRelation;
    @FXML private TableColumn<HouseholdMember, String> colPhone;
    @FXML private TableColumn<HouseholdMember, String> colStatus;

    @FXML private Button btnAddMember;
    @FXML private Button btnEditMember;
    @FXML private Button btnTransferMember;
    @FXML private Button btnRemoveMember;
    @FXML private Button btnExportPdf;
    @FXML private Button btnClose;

    private final HouseholdDAO householdDAO = new HouseholdDAO();
    private final HouseholdService householdService = new HouseholdService();
    private final ObservableList<HouseholdMember> memberList = FXCollections.observableArrayList();
    private Household currentHousehold;

    // Mặc định luôn che số CCCD
    private boolean showFullIdCard = false;

    @FXML
    public void initialize() {
        colFullName.setCellValueFactory(new PropertyValueFactory<>("fullName"));
        colDob.setCellValueFactory(new PropertyValueFactory<>("dob"));
        colGender.setCellValueFactory(new PropertyValueFactory<>("gender"));
        colRelation.setCellValueFactory(new PropertyValueFactory<>("relationWithOwner"));
        colPhone.setCellValueFactory(new PropertyValueFactory<>("phone"));
        colStatus.setCellValueFactory(new PropertyValueFactory<>("status"));

        // Định dạng ngày sinh dd/MM/yyyy
        colDob.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : item.format(DATE_FORMAT));
            }
        });

        setupIdCardColumn();
        setupContextMenu();

        tableMembers.setItems(memberList);
        TableColumnUtils.enableAutoFit(tableMembers);

        // Nhấp đúp vào dòng (các cột ngoài CCCD) để mở nhanh form sửa
        tableMembers.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2 && tableMembers.getSelectionModel().getSelectedItem() != null) {
                handleEditMember();
            }
        });
    }

    private void setupIdCardColumn() {
        colIdCard.setCellValueFactory(new PropertyValueFactory<>("idCard"));
        colIdCard.setCellFactory(col -> {
            TableCell<HouseholdMember, String> cell = new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null || item.isBlank()) {
                        setText(null);
                        setTooltip(null);
                        setStyle("");
                    } else {
                        setText(showFullIdCard ? item : SensitiveDataUtils.maskIdCard(item));
                        setTooltip(new Tooltip(
                                showFullIdCard
                                        ? "Bấm đúp để ẩn CCCD"
                                        : "Bấm đúp để nhập mật khẩu xem CCCD"
                        ));
                        setStyle("-fx-cursor: hand;");
                    }
                }
            };

            // Gắn sự kiện riêng trên ô CCCD để không đè lên sự kiện nhấp đúp của cả bảng
            cell.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !cell.isEmpty() && cell.getItem() != null && !cell.getItem().isBlank()) {
                    event.consume();
                    toggleIdCardVisibility();
                }
            });

            return cell;
        });
    }

    private void setupContextMenu() {
        ContextMenu menu = new ContextMenu();

        MenuItem itemToggleId = new MenuItem("Hiện / Ẩn số CCCD");
        itemToggleId.setOnAction(e -> toggleIdCardVisibility());

        MenuItem itemEdit = new MenuItem("Sửa thông tin thành viên");
        itemEdit.setOnAction(e -> handleEditMember());

        MenuItem itemTransfer = new MenuItem("Chuyển khẩu");
        itemTransfer.setOnAction(e -> handleTransferMember());

        MenuItem itemRemove = new MenuItem("Xóa khỏi hộ khẩu");
        itemRemove.setOnAction(e -> handleRemoveMember());

        menu.getItems().addAll(itemToggleId, new SeparatorMenuItem(), itemEdit, itemTransfer, itemRemove);
        tableMembers.setContextMenu(menu);
    }

    private void toggleIdCardVisibility() {
        if (showFullIdCard) {
            showFullIdCard = false;
            tableMembers.refresh();
            return;
        }

        boolean ok = SensitiveDataUtils.promptAndVerifyPassword(
                "Xác thực bảo mật",
                this::verifyCurrentUserPassword
        );

        if (ok) {
            showFullIdCard = true;
            tableMembers.refresh();
        }
    }

    private boolean verifyCurrentUserPassword(String enteredPassword) {
        if (enteredPassword == null || enteredPassword.isEmpty()) {
            return false;
        }
        User currentUser = SessionManager.getCurrentUser();
        if (currentUser == null) {
            AlertUtils.showWarning("Chưa đăng nhập", "Không tìm thấy phiên đăng nhập hiện tại.");
            return false;
        }
        String sql = "SELECT password_hash FROM users WHERE user_id = ? LIMIT 1";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, currentUser.getUserId());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String storedHash = rs.getString("password_hash");
                    return PasswordUtils.verifyPassword(enteredPassword, storedHash);
                }
            }
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi xác thực", "Không thể kiểm tra mật khẩu: " + e.getMessage());
        }
        return false;
    }

    public void setHousehold(Household household) {
        this.currentHousehold = household;
        this.showFullIdCard = false;
        if (household == null) {
            return;
        }
        updateHeaderLabels(household);
        loadMembers();
    }

    private void updateHeaderLabels(Household household) {
        lblHouseholdCode.setText(household.getHouseholdCode());
        lblRoomNumber.setText(household.getRoomNumber() != null && !household.getRoomNumber().isBlank()
                ? household.getRoomNumber() : "---");
        lblOwnerName.setText(household.getOwnerName() != null && !household.getOwnerName().isBlank()
                ? household.getOwnerName() : "---");
        String dateText = household.getDateIssued() != null
                ? household.getDateIssued().format(DATE_FORMAT) : "---";
        String statusText = household.getStatus() != null ? household.getStatus() : "";
        lblDateAndStatus.setText(dateText + "  |  " + statusText);
    }

    /**
     * Tải lại cả thông tin chung (Chủ hộ, Trạng thái) lẫn danh sách thành viên mới nhất từ DB.
     */
    public void loadMembers() {
        if (currentHousehold == null) {
            return;
        }
        try {
            List<HouseholdMember> members = householdDAO.getMembersByHouseholdId(currentHousehold.getHouseholdId());
            memberList.setAll(members);

            Household refreshed = householdDAO.getAllHouseholds().stream()
                    .filter(h -> h.getHouseholdId() == currentHousehold.getHouseholdId())
                    .findFirst()
                    .orElse(currentHousehold);
            this.currentHousehold = refreshed;
            updateHeaderLabels(refreshed);
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể tải danh sách thành viên: " + e.getMessage());
        }
    }

    @FXML
    private void handleAddMember() {
        if (currentHousehold == null) {
            AlertUtils.showWarning("Thiếu thông tin hộ khẩu", "Không xác định được sổ hộ khẩu hiện tại.");
            return;
        }
        openMemberDialog(null, "Thêm nhân khẩu - " + currentHousehold.getHouseholdCode());
    }

    @FXML
    private void handleEditMember() {
        if (currentHousehold == null) {
            return;
        }
        HouseholdMember selected = tableMembers.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn thành viên", "Vui lòng chọn một thành viên để sửa.");
            return;
        }
        openMemberDialog(selected, "Sửa nhân khẩu - " + selected.getFullName());
    }

    @FXML
    private void handleTransferMember() {
        if (currentHousehold == null) {
            return;
        }
        HouseholdMember selected = tableMembers.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn nhân khẩu", "Vui lòng chọn một thành viên để chuyển khẩu.");
            return;
        }

        try {
            List<Household> otherHouseholds = householdDAO.getAllHouseholds().stream()
                    .filter(h -> h.getHouseholdId() != currentHousehold.getHouseholdId())
                    .collect(Collectors.toList());
            if (otherHouseholds.isEmpty()) {
                AlertUtils.showWarning("Không có hộ đích", "Chưa có sổ hộ khẩu khác để chuyển đến.");
                return;
            }

            ChoiceDialog<Household> dialog = new ChoiceDialog<>(otherHouseholds.get(0), otherHouseholds);
            dialog.setTitle("Chuyển khẩu");
            dialog.setHeaderText("Chuyển khẩu cho nhân khẩu: " + selected.getFullName());
            dialog.setContentText("Chọn sổ hộ khẩu đích:");

            Optional<Household> targetOpt = dialog.showAndWait();
            targetOpt.ifPresent(target -> {
                try {
                    householdService.transferResidents(
                            List.of(selected.getResidentId()),
                            target.getHouseholdId(),
                            null,
                            "Thường trú"
                    );
                    loadMembers();
                    AlertUtils.showInfo("Thành công",
                            "Đã chuyển khẩu cho " + selected.getFullName() + " sang hộ " + target.getHouseholdCode() + ".");
                } catch (IllegalArgumentException | IllegalStateException | SQLException ex) {
                    AlertUtils.showError("Lỗi chuyển khẩu", ex.getMessage());
                }
            });
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể tải danh sách sổ hộ khẩu: " + e.getMessage());
        }
    }

        @FXML
    private void handleExportPdf() {
        if (currentHousehold == null) {
            AlertUtils.showWarning("Thiếu dữ liệu", "Không có thông tin hộ khẩu để xuất PDF.");
            return;
        }

        List<String> templates = List.of(
                "Phiếu xác nhận hộ khẩu",
                "Biên bản vi phạm / Xử phạt",
                "Thông báo kỷ luật / Nhắc nhở"
        );
        ChoiceDialog<String> typeDialog = new ChoiceDialog<>(templates.get(0), templates);
        typeDialog.setTitle("Chọn mẫu phiếu PDF");
        typeDialog.setHeaderText("Chọn loại văn bản hành chính cần xuất cho hộ " + currentHousehold.getHouseholdCode());
        typeDialog.setContentText("Loại phiếu:");

        Optional<String> chosenOpt = typeDialog.showAndWait();
        if (chosenOpt.isEmpty()) {
            return;
        }
        String docType = chosenOpt.get();

        // Nếu là Biên bản vi phạm hoặc Thông báo kỷ luật -> nhập thêm nội dung
        String docNumber = "";
        String legalBasis = "";
        String reason = "";
        String penalty = "";
        String deadline = "";

        if (!docType.equals(templates.get(0))) {
            javafx.scene.control.Dialog<Boolean> detailDialog = new javafx.scene.control.Dialog<>();
            detailDialog.setTitle("Thông tin " + docType);
            detailDialog.setHeaderText("Nhập nội dung chi tiết cho văn bản hành chính");

            javafx.scene.control.ButtonType btnOk = new javafx.scene.control.ButtonType(
                    "Xuất PDF", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
            detailDialog.getDialogPane().getButtonTypes().addAll(btnOk, javafx.scene.control.ButtonType.CANCEL);

            javafx.scene.control.TextField txtDocNo = new javafx.scene.control.TextField(
                    docType.contains("vi phạm") ? "01/BB-VP/BM" : "01/TB-KL/BM");
            javafx.scene.control.TextField txtBasis = new javafx.scene.control.TextField(
                    "Nội quy quản lý sử dụng chung cư Blue Moon");
            javafx.scene.control.TextArea txtReason = new javafx.scene.control.TextArea();
            txtReason.setPromptText("Ví dụ: Gây tiếng ồn sau 22h / Đỗ xe sai quy định...");
            txtReason.setPrefRowCount(3);
            txtReason.setWrapText(true);
            javafx.scene.control.TextField txtPenalty = new javafx.scene.control.TextField(
                    docType.contains("vi phạm") ? "Phạt tiền: 500.000 VNĐ" : "Cảnh cáo và yêu cầu khắc phục");
            javafx.scene.control.TextField txtDeadline = new javafx.scene.control.TextField(
                    LocalDate.now().plusDays(7).format(DATE_FORMAT));

            javafx.scene.layout.GridPane grid = new javafx.scene.layout.GridPane();
            grid.setHgap(10);
            grid.setVgap(10);
            grid.setPadding(new javafx.geometry.Insets(14));
            grid.addRow(0, new Label("Số văn bản:"), txtDocNo);
            grid.addRow(1, new Label("Căn cứ:"), txtBasis);
            grid.addRow(2, new Label("Nội dung / Lý do:"), txtReason);
            grid.addRow(3, new Label("Hình thức xử lý:"), txtPenalty);
            grid.addRow(4, new Label("Thời hạn chấp hành:"), txtDeadline);
            detailDialog.getDialogPane().setContent(grid);

            detailDialog.setResultConverter(b -> b == btnOk);
            if (detailDialog.showAndWait().orElse(false) != true) {
                return;
            }

            docNumber = txtDocNo.getText().trim();
            legalBasis = txtBasis.getText().trim();
            reason = txtReason.getText().trim();
            penalty = txtPenalty.getText().trim();
            deadline = txtDeadline.getText().trim();
        }

        String prefix = docType.contains("vi phạm") ? "BienBanViPham_"
                : docType.contains("kỷ luật") ? "ThongBaoKyLuat_" : "PhieuXacNhan_";

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Lưu " + docType);
        fileChooser.setInitialFileName(prefix + currentHousehold.getHouseholdCode() + ".pdf");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("PDF Files (*.pdf)", "*.pdf")
        );

        Stage stage = (Stage) (btnExportPdf != null ? btnExportPdf.getScene().getWindow() : tableMembers.getScene().getWindow());
        File file = fileChooser.showSaveDialog(stage);
        if (file == null) {
            return;
        }

        try {
            if (docType.equals(templates.get(0))) {
                HouseholdPdfExporter.exportHouseholdConfirmation(file, currentHousehold, memberList);
            } else {
                AlertUtils.showInfo("Đang cập nhật", "Chức năng xuất " + docType + " sẽ sớm được bổ sung.");
            }
            boolean openNow = AlertUtils.confirm(
                    "Xuất PDF thành công",
                    "Đã xuất " + docType.toLowerCase() + " ra file:\n" + file.getAbsolutePath()
                            + "\n\nBạn có muốn mở file PDF ngay bây giờ không?"
            );
            if (openNow && Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(file);
            }
        } catch (Exception e) {
            AlertUtils.showError("Lỗi xuất PDF", "Không thể tạo file PDF: " + e.getMessage());
        }
    }


    @FXML
    private void handleRemoveMember() {
        if (currentHousehold == null) {
            return;
        }
        HouseholdMember selected = tableMembers.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn thành viên", "Vui lòng chọn một thành viên để xóa khỏi hộ.");
            return;
        }
        if (!AlertUtils.confirm("Xác nhận xóa",
                "Bạn có chắc muốn gỡ " + selected.getFullName() + " khỏi sổ hộ khẩu "
                        + currentHousehold.getHouseholdCode() + "?")) {
            return;
        }
        try {
            if (householdService.removeMemberFromHousehold(selected.getResidentId())) {
                loadMembers();
                AlertUtils.showInfo("Thành công", "Đã gỡ thành viên " + selected.getFullName() + " khỏi hộ.");
            }
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể xóa thành viên khỏi hộ: " + e.getMessage());
        }
    }

    private void openMemberDialog(HouseholdMember member, String title) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.MEMBER_DIALOG));
            Parent root = loader.load();

            MemberDialogController controller = loader.getController();
            controller.setContext(currentHousehold.getHouseholdId(), member);

            Stage stage = new Stage();
            stage.setTitle(title);
            stage.setScene(new Scene(root));
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.showAndWait();

            if (controller.isSaved()) {
                loadMembers();
            }
        } catch (IOException e) {
            AlertUtils.showError("Lỗi giao diện", "Không thể mở form nhân khẩu: " + e.getMessage());
        }
    }

    @FXML
    private void handleClose() {
        showFullIdCard = false;
        Stage stage = (Stage) btnClose.getScene().getWindow();
        stage.close();
    }
}
