package com.allst.boot.doc.pdf;

import com.allst.boot.doc.DocException;
import com.allst.boot.doc.DocPayload;
import com.allst.boot.doc.DocType;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * PDF 方案一：Apache PDFBox——<b>提取与基础处理</b>。
 * <p>
 * 强项：读已有 PDF（文本提取、页数、拆分合并、加水印、转图片）。
 * 弱项：<b>从零排版复杂文档很痛苦</b>——它没有「段落/表格」概念，
 * 只能按坐标一行行画文字，换行分页全要自己算。
 * <p>
 * 所以分工是：<b>生成用 OpenPDF，处理用 PDFBox</b>。
 * <p>
 * ⚠️ PDFBox 3.x 破坏性变更：{@code PDDocument.load(...)} 已移除，
 * 改用 {@code Loader.loadPDF(...)}；字体改为 {@code new PDType1Font(Standard14Fonts.FontName.X)}。
 * 网上大量 2.x 教程在 3.x 下编译不过，这是最常见的迁移坑。
 */
@Service
public class PdfBoxService {

    /** 简单场景：按坐标画一行文字，生成单页 PDF。 */
    public DocPayload simple(String text) {
        try (PDDocument doc = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 18);
                cs.newLineAtOffset(72, 720); // 坐标原点在左下角
                cs.showText(text);
                cs.endText();
            }
            doc.save(out);
            return new DocPayload(out.toByteArray(), DocType.PDF.fileName("pdfbox-simple"), DocType.PDF);
        } catch (IOException ex) {
            throw new DocException("PDFBox 生成失败", ex);
        }
    }

    /**
     * 业务封装：提取 PDF 全文——最常见的业务需求（合同解析、发票识别前置、全文检索建索引）。
     * <p>
     * {@code setSortByPosition(true)} 让文字按版面位置排序，
     * 否则多栏排版会读出错乱顺序。{@code setStartPage/setEndPage} 可只取指定页。
     */
    public String extractText(byte[] pdf) {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(doc);
        } catch (IOException ex) {
            throw new DocException("PDF 文本提取失败", ex);
        }
    }

    /** 业务封装：按页区间提取，用于「只要合同前 3 页」这类场景。 */
    public String extractText(byte[] pdf, int startPage, int endPage) {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            stripper.setStartPage(startPage);
            stripper.setEndPage(endPage);
            return stripper.getText(doc);
        } catch (IOException ex) {
            throw new DocException("PDF 分页提取失败", ex);
        }
    }

    /** 业务封装：合并多个 PDF（如把正文与附件扫描件拼成一份归档件）。 */
    public DocPayload merge(List<byte[]> parts) {
        if (parts == null || parts.isEmpty()) {
            throw new DocException("待合并文件为空");
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDFMergerUtility merger = new PDFMergerUtility();
            merger.setDestinationStream(out);
            // PDFBox 3.x：addSource 不再接受 InputStream，改用 RandomAccessRead 实现
            for (byte[] part : parts) {
                merger.addSource(new org.apache.pdfbox.io.RandomAccessReadBuffer(part));
            }
            merger.mergeDocuments(null);
            return new DocPayload(out.toByteArray(), DocType.PDF.fileName("pdfbox-merged"), DocType.PDF);
        } catch (IOException ex) {
            throw new DocException("PDF 合并失败", ex);
        }
    }

    /** 业务封装：抽取指定页成新文档（1 基页码）。 */
    public DocPayload split(byte[] pdf, int fromPage, int toPage) {
        try (PDDocument source = Loader.loadPDF(pdf);
             PDDocument target = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            int total = source.getNumberOfPages();
            if (fromPage < 1 || toPage > total || fromPage > toPage) {
                throw new DocException("页码区间非法，文档共 " + total + " 页");
            }
            for (int i = fromPage - 1; i < toPage; i++) {
                target.addPage(source.getPage(i));
            }
            target.save(out);
            return new DocPayload(out.toByteArray(), DocType.PDF.fileName("pdfbox-split"), DocType.PDF);
        } catch (IOException ex) {
            throw new DocException("PDF 拆分失败", ex);
        }
    }

    public int pageCount(byte[] pdf) {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return doc.getNumberOfPages();
        } catch (IOException ex) {
            throw new DocException("PDF 页数读取失败", ex);
        }
    }
}