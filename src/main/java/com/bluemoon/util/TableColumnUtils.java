package com.bluemoon.util;

import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Control;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tự động căn độ rộng các cột TableView dựa trên nội dung thực tế để hiển thị trọn vẹn dữ liệu,
 * đồng thời phân bổ phần rộng còn dư (nếu có) để bảng luôn lấp đầy khung nhìn.
 */
public final class TableColumnUtils {

    private static final Font HEADER_FONT = Font.font("Segoe UI", FontWeight.BOLD, 14.0);
    private static final Font CELL_FONT = Font.font("Segoe UI", 14.5);
    private static final Font COMPACT_CELL_FONT = Font.font("Segoe UI", 13.5);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final double HEADER_PADDING = 34.0;
    private static final double CELL_PADDING = 36.0;
    private static final double COMPACT_CELL_PADDING = 20.0;
    private static final double MAX_AUTO_COLUMN_WIDTH = 650.0;
    private static final double SCROLLBAR_RESERVE = 18.0;
    private static final int MAX_SAMPLED_ROWS = 200;

    private TableColumnUtils() {
    }

    /** Bật chế độ tự căn độ rộng cột theo nội dung và dữ liệu hiện tại của bảng. */
    public static <S> void enableAutoFit(TableView<S> table) {
        if (table == null) {
            return;
        }
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);

        AtomicBoolean scheduled = new AtomicBoolean(false);
        Runnable scheduleFit = () -> {
            if (scheduled.compareAndSet(false, true)) {
                Runnable task = () -> {
                    scheduled.set(false);
                    autoFitColumns(table);
                };
                if (Platform.isFxApplicationThread()) {
                    Platform.runLater(task);
                } else {
                    task.run();
                }
            }
        };

        ListChangeListener<S> rowListener = change -> scheduleFit.run();
        if (table.getItems() != null) {
            table.getItems().addListener(rowListener);
        }
        table.itemsProperty().addListener((obs, oldList, newList) -> {
            if (oldList != null) {
                oldList.removeListener(rowListener);
            }
            if (newList != null) {
                newList.addListener(rowListener);
            }
            scheduleFit.run();
        });
        table.widthProperty().addListener((obs, oldWidth, newWidth) -> {
            if (newWidth != null && newWidth.doubleValue() > 0) {
                scheduleFit.run();
            }
        });
        table.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                scheduleFit.run();
            }
        });
        scheduleFit.run();
    }

    /** Tính lại độ rộng các cột dựa trên tiêu đề và nội dung các dòng hiện có. */
    public static <S> void autoFitColumns(TableView<S> table) {
        if (table == null || table.getColumns().isEmpty()) {
            return;
        }
        List<TableColumn<S, ?>> columns = table.getColumns();
        int count = columns.size();
        double[] widths = new double[count];
        double totalNeeded = 0.0;

        boolean compact = table.getStyleClass().contains("data-table");
        Font cellFont = compact ? COMPACT_CELL_FONT : CELL_FONT;
        double cellPadding = compact ? COMPACT_CELL_PADDING : CELL_PADDING;
        double headerPad = compact ? 22.0 : HEADER_PADDING;

        ObservableList<S> items = table.getItems();
        int limit = items == null ? 0 : Math.min(items.size(), MAX_SAMPLED_ROWS);

        for (int i = 0; i < count; i++) {
            TableColumn<S, ?> col = columns.get(i);
            double width = measureText(col.getText(), HEADER_FONT) + headerPad;

            for (int r = 0; r < limit; r++) {
                String text = extractDisplayText(col, items.get(r));
                if (!text.isEmpty()) {
                    width = Math.max(width, measureText(text, cellFont) + cellPadding);
                }
            }
            width = Math.min(width, MAX_AUTO_COLUMN_WIDTH);
            widths[i] = Math.max(48.0, Math.ceil(width));
            totalNeeded += widths[i];
        }

        double available = table.getWidth() - SCROLLBAR_RESERVE;
        if (available > totalNeeded && totalNeeded > 0) {
            double extra = available - totalNeeded;
            for (int i = 0; i < count; i++) {
                widths[i] = Math.floor(widths[i] + extra * (widths[i] / totalNeeded));
            }
        }

        for (int i = 0; i < count; i++) {
            TableColumn<S, ?> col = columns.get(i);
            col.setMinWidth(Math.min(widths[i], 48.0));
            if (Math.abs(col.getPrefWidth() - widths[i]) > 0.5) {
                col.setPrefWidth(widths[i]);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <S, T> String extractDisplayText(TableColumn<S, T> column, S row) {
        if (column == null || row == null || column.getCellValueFactory() == null) {
            return "";
        }
        ObservableValue<T> obs = column.getCellValueFactory()
                .call(new TableColumn.CellDataFeatures<>(column.getTableView(), column, row));
        if (obs == null || obs.getValue() == null) {
            return "";
        }
        T val = obs.getValue();
        if (val instanceof BigDecimal bd) {
            String formatted = CurrencyUtils.formatVnd(bd);
            String plain = bd.toPlainString();
            return formatted.length() >= plain.length() ? formatted : plain;
        }
        if (val instanceof LocalDate date) {
            return DATE_FORMATTER.format(date);
        }
        return val.toString();
    }

    private static double measureText(String text, Font font) {
        if (text == null || text.isEmpty()) {
            return 0.0;
        }
        Text probe = new Text(text);
        probe.setFont(font);
        return probe.getLayoutBounds().getWidth();
    }

    /**
     * Bật xuống dòng tự động (wrapText) và Tooltip cho cột văn bản dài,
     * đồng thời giữ nguyên chiều rộng tối thiểu an toàn cho các cột còn lại để toàn bộ thông tin đều đọc được.
     */
    @SafeVarargs
    public static <S> void enableWrappedColumns(TableView<S> table, TableColumn<S, String>... wrappedColumns) {
        if (table == null) {
            return;
        }
        for (TableColumn<S, String> col : wrappedColumns) {
            if (col == null) {
                continue;
            }
            col.setCellFactory(tc -> new TableCell<>() {
                private final Text textNode = new Text();
                private final VBox wrapper = new VBox(textNode);
                {
                    textNode.getStyleClass().add("wrapped-cell-text");
                    textNode.setFont(CELL_FONT);
                    textNode.wrappingWidthProperty().bind(tc.widthProperty().subtract(28));
                    wrapper.setAlignment(Pos.CENTER_LEFT);
                    wrapper.setPadding(new Insets(4, 0, 4, 0));
                    setPrefHeight(Control.USE_COMPUTED_SIZE);
                }

                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null || item.isEmpty()) {
                        setGraphic(null);
                        setTooltip(null);
                    } else {
                        textNode.setText(item);
                        setGraphic(wrapper);
                        setTooltip(new Tooltip(item));
                    }
                }
            });
        }
        enableAutoFitWithMinimums(table, wrappedColumns);
    }

    @SafeVarargs
    private static <S> void enableAutoFitWithMinimums(TableView<S> table, TableColumn<S, String>... wrappedColumns) {
        List<TableColumn<S, ?>> wrappedSet = List.of(wrappedColumns);
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);

        AtomicBoolean scheduled = new AtomicBoolean(false);
        Runnable fit = () -> {
            if (scheduled.compareAndSet(false, true)) {
                Runnable task = () -> {
                    scheduled.set(false);
                    int count = table.getColumns().size();
                    double[] fixedWidths = new double[count];
                    double fixedSum = 0.0;
                    for (int i = 0; i < count; i++) {
                        TableColumn<S, ?> col = table.getColumns().get(i);
                        if (wrappedSet.contains(col)) {
                            continue;
                        }
                        double width = measureText(col.getText(), HEADER_FONT) + 22.0;
                        ObservableList<S> items = table.getItems();
                        int limit = items == null ? 0 : Math.min(items.size(), MAX_SAMPLED_ROWS);
                        for (int r = 0; r < limit; r++) {
                            String text = extractDisplayText(col, items.get(r));
                            if (!text.isEmpty()) {
                                width = Math.max(width, measureText(text, CELL_FONT) + 26.0);
                            }
                        }
                        double exact = Math.ceil(Math.max(44.0, Math.min(width, 220.0)));
                        fixedWidths[i] = exact;
                        fixedSum += exact;
                    }

                    double reserve = 4.0;
                    double available = table.getWidth() > 0 ? table.getWidth() - reserve : 0.0;
                    int wrappedCount = wrappedSet.size();
                    double minWrappedTotal = wrappedCount * 90.0;
                    double wrappedTotal = available > 0 ? Math.max(minWrappedTotal, available - fixedSum) : wrappedCount * 160.0;

                    int wrappedSeen = 0;
                    for (int i = 0; i < count; i++) {
                        TableColumn<S, ?> col = table.getColumns().get(i);
                        double target;
                        if (wrappedSet.contains(col)) {
                            double ratio = wrappedCount == 2 ? (wrappedSeen == 0 ? 0.46 : 0.54) : (1.0 / wrappedCount);
                            target = Math.floor(wrappedTotal * ratio);
                            wrappedSeen++;
                            col.setMinWidth(100.0);
                            col.setMaxWidth(Double.MAX_VALUE);
                        } else {
                            target = fixedWidths[i];
                            col.setMinWidth(Math.min(target, 44.0));
                        }
                        if (Math.abs(col.getPrefWidth() - target) > 0.5) {
                            col.setPrefWidth(target);
                        }
                    }
                };
                if (Platform.isFxApplicationThread()) {
                    Platform.runLater(task);
                } else {
                    task.run();
                }
            }
        };

        ListChangeListener<S> rowListener = change -> fit.run();
        if (table.getItems() != null) {
            table.getItems().addListener(rowListener);
        }
        table.itemsProperty().addListener((obs, oldList, newList) -> {
            if (oldList != null) oldList.removeListener(rowListener);
            if (newList != null) newList.addListener(rowListener);
            fit.run();
        });
        table.widthProperty().addListener((obs, oldW, newW) -> {
            if (newW != null && newW.doubleValue() > 0) fit.run();
        });
        fit.run();
    }
}
