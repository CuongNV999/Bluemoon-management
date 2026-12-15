package com.bluemoon.util;

import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;

/** Tiện ích dùng chung cho nút phễu (Bộ lọc) và cửa sổ lọc thả xuống trên các màn hình tra cứu. */
public final class FilterPopoverUtils {

    private static final String FUNNEL_SVG_PATH = "M1 2 H13 L8.5 7.5 V12.5 L5.5 11.2 V7.5 Z";
    private static final String ACTIVE_CLASS = "filter-funnel-active";

    private FilterPopoverUtils() {
    }

    /** Gắn icon phễu, trạng thái đóng mặc định và hành vi bấm ra ngoài / nhấn Esc để đóng cửa sổ lọc. */
    public static void configurePopover(Button toggleButton, Pane backdrop, Pane popover) {
        if (toggleButton != null) {
            toggleButton.setGraphic(createFunnelIcon(false));
            toggleButton.setGraphicTextGap(7);
        }
        hidePopover(backdrop, popover);
        if (backdrop != null) {
            backdrop.setOnMouseClicked(e -> hidePopover(backdrop, popover));
        }
        if (popover != null) {
            popover.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ESCAPE) {
                    hidePopover(backdrop, popover);
                }
            });
        }
    }

    public static void togglePopover(Pane backdrop, Pane popover) {
        if (popover == null) {
            return;
        }
        if (popover.isVisible()) {
            hidePopover(backdrop, popover);
        } else {
            showPopover(backdrop, popover);
        }
    }

    public static void showPopover(Pane backdrop, Pane popover) {
        if (backdrop != null) {
            backdrop.setManaged(true);
            backdrop.setVisible(true);
            backdrop.toFront();
        }
        if (popover != null) {
            popover.setManaged(true);
            popover.setVisible(true);
            popover.toFront();
        }
    }

    public static void hidePopover(Pane backdrop, Pane popover) {
        if (popover != null) {
            popover.setVisible(false);
            popover.setManaged(false);
        }
        if (backdrop != null) {
            backdrop.setVisible(false);
            backdrop.setManaged(false);
        }
    }

    /** Cập nhật số tiêu chí đang lọc và màu nổi bật trên nút phễu. */
    public static void updateFilterBadge(Button toggleButton, int activeCount) {
        updateFilterBadge(toggleButton, activeCount, "Bộ lọc");
    }

    /** Cập nhật số tiêu chí đang lọc với nhãn tùy chỉnh trên nút phễu. */
    public static void updateFilterBadge(Button toggleButton, int activeCount, String baseLabel) {
        if (toggleButton == null) {
            return;
        }
        String label = baseLabel == null || baseLabel.isBlank() ? "Bộ lọc" : baseLabel;
        boolean active = activeCount > 0;
        toggleButton.setText(active ? label + " (" + activeCount + ")" : label);
        toggleButton.setGraphic(createFunnelIcon(active));
        toggleButton.getStyleClass().remove(ACTIVE_CLASS);
        if (active) {
            toggleButton.getStyleClass().add(ACTIVE_CLASS);
        }
    }

    private static SVGPath createFunnelIcon(boolean active) {
        SVGPath icon = new SVGPath();
        icon.setContent(FUNNEL_SVG_PATH);
        icon.setFill(active ? Color.web("#1d4ed8") : Color.web("#334155"));
        return icon;
    }
}
