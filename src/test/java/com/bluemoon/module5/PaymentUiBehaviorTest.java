package com.bluemoon.module5;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.controller.module5_payment.PaymentController;
import com.bluemoon.dao.module5_payment.PaymentDAO;
import com.bluemoon.service.module5_payment.StatisticService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.*;
import javafx.scene.chart.PieChart;
import javafx.scene.control.Label;
import org.junit.jupiter.api.*;
import java.lang.reflect.Method;
import java.math.*;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class PaymentUiBehaviorTest {
    @BeforeAll static void setup() throws Exception {
        Assumptions.assumeTrue(System.getenv("DISPLAY")!=null || System.getProperty("os.name").startsWith("Windows"));
        System.setProperty("bluemoon.module5.autoload","false");
        CountDownLatch ready=new CountDownLatch(1);
        try {Platform.startup(ready::countDown);}catch(IllegalStateException e){ready.countDown();}
        assertTrue(ready.await(15,TimeUnit.SECONDS));Platform.setImplicitExit(false);
    }
    private void fx(Runnable work) throws Exception {
        CompletableFuture<Void> done=new CompletableFuture<>();
        Platform.runLater(() -> {try{work.run();done.complete(null);}catch(Throwable e){done.completeExceptionally(e);}});
        done.get(15,TimeUnit.SECONDS);
    }
    @Test void parserDoesNotSilentlyRoundFractionalCent() throws Exception {
        Method parser=PaymentController.class.getDeclaredMethod("parseMoney",String.class);parser.setAccessible(true);
        assertNull(parser.invoke(null,""));assertNull(parser.invoke(null,"1.001"));assertNull(parser.invoke(null,"không phải số"));
        assertEquals(0,((BigDecimal)parser.invoke(null,"1000.01")).compareTo(new BigDecimal("1000.01")));
    }
    @Test void chartsUseAllBillsAndLocalizedStatuses() throws Exception {
        fx(() -> {
            try {
                FXMLLoader loader=new FXMLLoader(getClass().getResource(ViewPaths.STATISTIC));
                Parent root=loader.load();Scene scene=new Scene(root,1400,960);root.applyCss();root.layout();
                PaymentController.StatisticController controller=loader.getController();
                LocalDate due=LocalDate.of(2026,10,25);
                var paid=new PaymentDAO.BillSummary(1,"P101","Kỳ 10",due,new BigDecimal("100"),new BigDecimal("100"),BigDecimal.ZERO,"Đã nộp");
                var partial=new PaymentDAO.BillSummary(2,"P102","Kỳ 10",due,new BigDecimal("100"),new BigDecimal("30"),new BigDecimal("70"),"Còn nợ");
                var unpaid=new PaymentDAO.BillSummary(3,"P103","Kỳ 10",due,new BigDecimal("200"),BigDecimal.ZERO,new BigDecimal("200"),"Chưa nộp");
                Method render=controller.getClass().getDeclaredMethod("render",List.class,List.class,List.class);render.setAccessible(true);
                render.invoke(controller,List.of(new StatisticService.RevenuePoint("2026-10",new BigDecimal("999"))),List.of(partial,unpaid),List.of(paid,partial,unpaid));
                // Gọi render lần 2 để kiểm tra cập nhật biểu đồ nhiều lần không nhân đôi series hay lỗi nhãn PieChart
                render.invoke(controller,List.of(new StatisticService.RevenuePoint("2026-10",new BigDecimal("999"))),List.of(partial,unpaid),List.of(paid,partial,unpaid));
                String expected=new BigDecimal("130").multiply(new BigDecimal("100")).divide(new BigDecimal("400"),2,RoundingMode.HALF_UP).toPlainString()+"%";
                assertEquals(expected,((Label)scene.lookup("#completionCard")).getText());
                javafx.scene.chart.BarChart<?,?> bar=(javafx.scene.chart.BarChart<?,?>)scene.lookup("#revenueChart");
                assertEquals(1,bar.getData().size());
                PieChart pie=(PieChart)scene.lookup("#statusChart");assertEquals(3,pie.getData().size());
                assertFalse(pie.getLabelsVisible());
                assertTrue(pie.getData().stream().allMatch(x -> x.getPieValue()==1));
                assertEquals("999 VNĐ",((Label)scene.lookup("#revenueCard")).getText());
                assertEquals("270 VNĐ",((Label)scene.lookup("#debtCard")).getText());
            } catch(Exception e){throw new RuntimeException(e);}
        });
    }
    @Test void invoiceDialogDisplaysSavedReceiptValues() throws Exception {
        var receipt=new com.bluemoon.model.module5_payment.PaymentReceipt(17,"BL-DEMO-17",7,2,new BigDecimal("1770000.00"),"Tiền mặt",LocalDate.of(2026,10,20),"Ghi chú tiếng Việt","P104","Lê Khánh Đạt");
        fx(() -> {
            try {
                FXMLLoader loader=new FXMLLoader(getClass().getResource(ViewPaths.INVOICE_DIALOG));Parent root=loader.load();Scene scene=new Scene(root,800,680);root.applyCss();root.layout();
                ((PaymentController.InvoiceController)loader.getController()).setReceipt(receipt);
                assertEquals("BL-DEMO-17",((Label)scene.lookup("#receiptCodeLabel")).getText());
                assertEquals("P104",((Label)scene.lookup("#roomLabel")).getText());
                assertEquals("Lê Khánh Đạt",((Label)scene.lookup("#collectorLabel")).getText());
                assertEquals("1.770.000 VNĐ",((Label)scene.lookup("#totalLabel")).getText());
            } catch(Exception e){throw new RuntimeException(e);}
        });
    }
}
