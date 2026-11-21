package com.bluemoon.module5;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.*;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class JavaFxSmokeTest {
    @BeforeAll static void toolkit() throws Exception {
        Assumptions.assumeTrue(System.getenv("DISPLAY") != null || System.getProperty("os.name").startsWith("Windows"), "Cần display/xvfb-run để kiểm thử JavaFX");
        System.setProperty("bluemoon.module5.autoload","false");
        CountDownLatch latch=new CountDownLatch(1);
        try { Platform.startup(latch::countDown); } catch(IllegalStateException e) { latch.countDown(); }
        assertTrue(latch.await(15,TimeUnit.SECONDS)); Platform.setImplicitExit(false);
    }
    private void load(String file,int width,int height) throws Exception {
        CompletableFuture<Void> done=new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                var resource=getClass().getResource("/com/bluemoon/view/"+file);
                assertNotNull(resource);
                Parent root=new FXMLLoader(resource).load();
                assertNotNull(root);
                Scene scene=new Scene(root,width,height); root.applyCss(); root.layout();
                String screenshots=System.getenv("MODULE5_SMOKE_SCREENSHOT_DIR");
                if(screenshots!=null) {
                    Files.createDirectories(Path.of(screenshots));
                    WritableImage image=scene.snapshot(null);
                    BufferedImage buffer=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
                    int[] pixels=new int[width*height];
                    image.getPixelReader().getPixels(0,0,width,height,javafx.scene.image.PixelFormat.getIntArgbInstance(),pixels,0,width);
                    buffer.setRGB(0,0,width,height,pixels,0,width);
                    ImageIO.write(buffer,"png",Path.of(screenshots,file.replace(".fxml",".png")).toFile());
                }
                done.complete(null);
            } catch(Throwable error) { done.completeExceptionally(error); }
        });
        done.get(20,TimeUnit.SECONDS);
    }
    @Test void paymentViewLoads() throws Exception { load("PaymentView.fxml",1360,900); }
    @Test void statisticViewLoads() throws Exception { load("StatisticView.fxml",1360,1000); }
    @Test void invoiceDialogLoads() throws Exception { load("InvoiceDialog.fxml",780,650); }
    @Test void dashboardAliasLoads() throws Exception { load("StatisticDashboardView.fxml",1360,1000); }
}
