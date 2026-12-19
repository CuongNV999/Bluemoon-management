package com.bluemoon.module5;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.controller.module5_payment.PaymentController;
import com.bluemoon.dao.module5_payment.PaymentDAO;
import com.bluemoon.model.module5_payment.PaymentReceipt;
import com.bluemoon.service.module5_payment.StatisticService;
import com.bluemoon.util.PaymentPdfExporter;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.image.*;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.concurrent.*;

/** Lấy bằng chứng từ DB cấu hình ngoài source; không ghi/chỉnh dữ liệu nghiệp vụ. */
public final class Module5Evidence {
    private static Path images;
    private static Stage stage;
    private static <T> T fx(Callable<T> work) throws Exception {
        CompletableFuture<T> done=new CompletableFuture<>();
        Platform.runLater(() -> {try {done.complete(work.call());}catch(Throwable e){done.completeExceptionally(e);}});
        return done.get(15,TimeUnit.SECONDS);
    }
    private static void waitUntil(Callable<Boolean> condition) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);
        while(System.nanoTime()<deadline) {if(fx(condition))return; Thread.sleep(100);}
        throw new IllegalStateException("Hết thời gian chờ dữ liệu giao diện");
    }
    private static void save(Scene scene,String name) throws Exception {
        fx(() -> {
            scene.getRoot().applyCss();scene.getRoot().layout();
            WritableImage image=scene.snapshot(null);int width=(int)image.getWidth(),height=(int)image.getHeight();
            int[] pixels=new int[width*height];image.getPixelReader().getPixels(0,0,width,height,PixelFormat.getIntArgbInstance(),pixels,0,width);
            BufferedImage png=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);png.setRGB(0,0,width,height,pixels,0,width);
            ImageIO.write(png,"png",images.resolve(name).toFile());return null;
        });
    }
    @SuppressWarnings("unchecked") public static void main(String[] args) throws Exception {
        images=Path.of(args[0]);Files.createDirectories(images);System.setProperty("bluemoon.module5.autoload","true");
        CountDownLatch ready=new CountDownLatch(1);Platform.startup(ready::countDown);ready.await();Platform.setImplicitExit(false);
        try {
            FXMLLoader paymentLoader=new FXMLLoader(Module5Evidence.class.getResource(ViewPaths.PAYMENT));
            Scene payment=fx(() -> {Parent root=paymentLoader.load();stage=new Stage();Scene scene=new Scene(root,1400,1260);stage.setScene(scene);stage.show();return scene;});
            PaymentController controller=paymentLoader.getController();
            waitUntil(() -> !controller.busyProperty().get() && !((TableView<?>)payment.lookup("#billTable")).getItems().isEmpty());
            fx(() -> {
                TableView<PaymentDAO.BillSummary> table=(TableView<PaymentDAO.BillSummary>)payment.lookup("#billTable");
                table.getSelectionModel().select(table.getItems().stream().filter(x -> x.billId()==7).findFirst().orElseThrow());
                table.scrollTo(table.getSelectionModel().getSelectedIndex());
                ComboBox<PaymentDAO.Collector> collector=(ComboBox<PaymentDAO.Collector>)payment.lookup("#collectorCombo");
                collector.setValue(collector.getItems().stream().filter(x -> x.userId()==2).findFirst().orElseThrow());
                ((TextField)payment.lookup("#tenderedField")).setText("2000000");return null;
            });
            waitUntil(() -> !controller.busyProperty().get()
                    && !((TableView<?>)payment.lookup("#receiptTable")).getItems().isEmpty());
            Thread.sleep(300);save(payment,"payment.png");
            FXMLLoader statsLoader=new FXMLLoader(Module5Evidence.class.getResource(ViewPaths.STATISTIC));
            Scene stats=fx(() -> {Parent root=statsLoader.load();Scene scene=new Scene(root,1400,960);stage.setScene(scene);return scene;});
            waitUntil(() -> ((TableView<?>)stats.lookup("#debtTable")).getItems().size()==6);
            Thread.sleep(500);save(stats,"statistics.png");
            FXMLLoader receiptLoader=new FXMLLoader(Module5Evidence.class.getResource(ViewPaths.INVOICE_DIALOG));
            PaymentReceipt receipt=new PaymentDAO().listReceipts(7).get(0);
            Scene invoice=fx(() -> {Parent root=receiptLoader.load();((PaymentController.InvoiceController)receiptLoader.getController()).setReceipt(receipt);Scene scene=new Scene(root,800,680);stage.setScene(scene);return scene;});
            save(invoice,"receipt.png");
            Path outputs=images.getParent().resolve("examples");Files.createDirectories(outputs);
            PaymentPdfExporter.exportReceipt(outputs.resolve("bien-lai-mau.pdf"),receipt);
            new StatisticService().exportExcel(outputs.resolve("bao-cao-mau.xlsx"),LocalDate.of(2026,1,1),LocalDate.of(2026,11,9),StatisticService.Granularity.MONTH);
            System.out.println("Đã tạo ảnh và báo cáo mẫu từ DB thật: "+images);
        } finally {Platform.exit();}
    }
}
