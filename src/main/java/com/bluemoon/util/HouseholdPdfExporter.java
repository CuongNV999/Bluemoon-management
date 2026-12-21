package com.bluemoon.util;

import com.bluemoon.model.module2_household.Household;
import com.bluemoon.model.module2_household.HouseholdMember;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import java.awt.Color;
import java.io.File;
import java.io.FileOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class HouseholdPdfExporter {

    private static BaseFont loadVietnameseFont() throws Exception {
        String[] fontPaths = {
                "C:\\Windows\\Fonts\\arial.ttf",
                "C:\\Windows\\Fonts\\tahoma.ttf",
                "C:\\Windows\\Fonts\\times.ttf"
        };
        for (String path : fontPaths) {
            File f = new File(path);
            if (f.exists()) {
                return BaseFont.createFont(path, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            }
        }
        return BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
    }

    public static void exportHouseholdConfirmation(
            File targetFile,
            Household household,
            List<HouseholdMember> members
    ) throws Exception {
        Document document = new Document(PageSize.A4, 36, 36, 40, 40);
        PdfWriter.getInstance(document, new FileOutputStream(targetFile));
        document.open();

        BaseFont bf = loadVietnameseFont();
        Font orgFont = new Font(bf, 11, Font.BOLD, new Color(30, 58, 138));
        Font titleFont = new Font(bf, 16, Font.BOLD, Color.BLACK);
        Font subtitleFont = new Font(bf, 10, Font.ITALIC, Color.DARK_GRAY);
        Font labelFont = new Font(bf, 11, Font.BOLD, Color.BLACK);
        Font textFont = new Font(bf, 11, Font.NORMAL, Color.BLACK);
        Font headerFont = new Font(bf, 10, Font.BOLD, Color.WHITE);
        Font cellFont = new Font(bf, 10, Font.NORMAL, Color.BLACK);

        // 1. Tiêu đề
        Paragraph org = new Paragraph("BAN QUẢN LÝ CHUNG CƯ BLUE MOON", orgFont);
        org.setAlignment(Element.ALIGN_CENTER);
        document.add(org);

        Paragraph title = new Paragraph("PHIẾU XÁC NHẬN THÔNG TIN SỔ HỘ KHẨU", titleFont);
        title.setAlignment(Element.ALIGN_CENTER);
        title.setSpacingBefore(6);
        document.add(title);

        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        Paragraph dateNote = new Paragraph("Ngày xuất phiếu: " + LocalDate.now().format(dtf), subtitleFont);
        dateNote.setAlignment(Element.ALIGN_CENTER);
        dateNote.setSpacingAfter(18);
        document.add(dateNote);

        // 2. Bảng thông tin chung của hộ khẩu
        PdfPTable infoTable = new PdfPTable(2);
        infoTable.setWidthPercentage(100);
        infoTable.setWidths(new float[]{32f, 68f});
        infoTable.setSpacingAfter(16);

        addInfoRow(infoTable, "Mã sổ hộ khẩu:", safe(household.getHouseholdCode()), labelFont, textFont);
        addInfoRow(infoTable, "Số phòng / Căn hộ:", safe(household.getRoomNumber()), labelFont, textFont);
        addInfoRow(infoTable, "Chủ hộ:", safe(household.getOwnerName()), labelFont, textFont);
        addInfoRow(infoTable, "Ngày lập sổ:",
                household.getDateIssued() != null ? household.getDateIssued().format(dtf) : "—",
                labelFont, textFont);
        addInfoRow(infoTable, "Trạng thái:", safe(household.getStatus()), labelFont, textFont);
        addInfoRow(infoTable, "Tổng số thành viên:", String.valueOf(members != null ? members.size() : 0), labelFont, textFont);
        document.add(infoTable);

        // 3. Tiêu đề danh sách thành viên
        Paragraph secTitle = new Paragraph("DANH SÁCH THÀNH VIÊN TRONG HỘ", labelFont);
        secTitle.setSpacingAfter(8);
        document.add(secTitle);

        // 4. Bảng thành viên
        PdfPTable table = new PdfPTable(5);
        table.setWidthPercentage(100);
        table.setWidths(new float[]{8f, 30f, 18f, 22f, 22f});

        String[] headers = {"STT", "Họ và tên", "Ngày sinh", "Quan hệ chủ hộ", "Trạng thái cư trú"};
        for (String h : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(h, headerFont));
            cell.setBackgroundColor(new Color(30, 58, 138));
            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
            cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            cell.setPadding(6);
            table.addCell(cell);
        }

        if (members == null || members.isEmpty()) {
            PdfPCell emptyCell = new PdfPCell(new Phrase("Chưa có thành viên nào trong sổ hộ khẩu này.", cellFont));
            emptyCell.setColspan(5);
            emptyCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            emptyCell.setPadding(8);
            table.addCell(emptyCell);
        } else {
            int stt = 1;
            for (HouseholdMember r : members) {
                addCell(table, String.valueOf(stt++), cellFont, Element.ALIGN_CENTER);
                addCell(table, safe(r.getFullName()), cellFont, Element.ALIGN_LEFT);
                addCell(table, r.getDob() != null ? r.getDob().format(dtf) : "—", cellFont, Element.ALIGN_CENTER);
                addCell(table, safe(r.getRelationWithOwner()), cellFont, Element.ALIGN_CENTER);
                addCell(table, safe(r.getStatus()), cellFont, Element.ALIGN_CENTER);
            }
        }
        document.add(table);

        // 5. Phần ký xác nhận
        PdfPTable signTable = new PdfPTable(2);
        signTable.setWidthPercentage(100);
        signTable.setSpacingBefore(36);

        PdfPCell leftSign = new PdfPCell(new Phrase("CHỦ HỘ\n(Ký, ghi rõ họ tên)", labelFont));
        leftSign.setBorder(PdfPCell.NO_BORDER);
        leftSign.setHorizontalAlignment(Element.ALIGN_CENTER);
        signTable.addCell(leftSign);

        PdfPCell rightSign = new PdfPCell(new Phrase("ĐẠI DIỆN BAN QUẢN LÝ\n(Ký, đóng dấu)", labelFont));
        rightSign.setBorder(PdfPCell.NO_BORDER);
        rightSign.setHorizontalAlignment(Element.ALIGN_CENTER);
        signTable.addCell(rightSign);

        document.add(signTable);
        document.close();
    }

    private static void addInfoRow(PdfPTable table, String label, String value, Font labelFont, Font valueFont) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, labelFont));
        c1.setBorder(PdfPCell.NO_BORDER);
        c1.setPaddingBottom(5);
        table.addCell(c1);

        PdfPCell c2 = new PdfPCell(new Phrase(value, valueFont));
        c2.setBorder(PdfPCell.NO_BORDER);
        c2.setPaddingBottom(5);
        table.addCell(c2);
    }

    private static void addCell(PdfPTable table, String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(5);
        table.addCell(cell);
    }

    private static String safe(String s) {
        return (s == null || s.isBlank()) ? "—" : s;
    }
}
