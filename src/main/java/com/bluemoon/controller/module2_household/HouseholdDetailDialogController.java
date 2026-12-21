package com.bluemoon.controller.module2_household;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.dao.module2_household.HouseholdDAO;
import com.bluemoon.model.module2_household.Household;
import com.bluemoon.model.module2_household.HouseholdMember;
import com.bluemoon.service.module2_household.HouseholdService;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.HouseholdPdfExporter;
import com.bluemoon.util.TableColumnUtils;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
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

    @FXML
    public void initialize() {
        colFullName.setCellValueFactory(new PropertyValueFactory<>("fullName"));
        colDob.setCellValueFactory(new PropertyValueFactory<>("dob"));
        colGender.setCellValueFactory(new PropertyValueFactory<>("gender"));
        colIdCard.setCellValueFactory(new PropertyValueFactory<>("idCard"));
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

        tableMembers.setItems(memberList);
        TableColumnUtils.enableAutoFit(tableMembers);

        // Nhấp đúp vào 1 dòng thành viên để mở nhanh form sửa
        tableMembers.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2 && tableMembers.getSelectionModel().getSelectedItem() != null) {
                handleEditMember();
            }
        });
    }

    public void setHousehold(Household household) {
        this.currentHousehold = household;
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

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Lưu Phiếu xác nhận Sổ hộ khẩu");
        fileChooser.setInitialFileName("PhieuXacNhan_" + currentHousehold.getHouseholdCode() + ".pdf");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("PDF Files (*.pdf)", "*.pdf")
        );

        Stage stage = (Stage) (btnExportPdf != null ? btnExportPdf.getScene().getWindow() : tableMembers.getScene().getWindow());
        File file = fileChooser.showSaveDialog(stage);
        if (file == null) {
            return;
        }

        try {
            HouseholdPdfExporter.exportHouseholdConfirmation(file, currentHousehold, memberList);
            boolean openNow = AlertUtils.confirm(
                    "Xuất PDF thành công",
                    "Đã xuất phiếu xác nhận ra file:\n" + file.getAbsolutePath() + "\n\nBạn có muốn mở file PDF ngay bây giờ không?"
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
        Stage stage = (Stage) btnClose.getScene().getWindow();
        stage.close();
    }
}
