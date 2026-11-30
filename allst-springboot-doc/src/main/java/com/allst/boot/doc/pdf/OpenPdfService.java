package com.allst.boot.doc.pdf;

import com.allst.boot.doc.DocException;
import com.allst.boot.doc.DocPayload;
import com.allst.boot.doc.DocType;
import com.allst.boot.model.InfoBo;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.PdfWriter;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.List;

/**
 * PDF 方案二：OpenPDF——<b>读写一体</b>（iText 4 的开源分支，LGPL/MPL 双许可）。
 * <p>
 * 相比 PDFBox 的优势：<b>有 Document / Paragraph / PdfPTable 高层概念</b>，
 * 自动换行、自动分页、表格跨页续表头，生成正式报表非常顺手。
 * 同时它也带 PdfReader + PdfTextExtractor，能读能写，一个库覆盖两端。
 * <p>
 * ⚠️ 版本注意：OpenPDF <b>2.x 起要求 JDK 17</b>，本模块 Java 11 故锁 1.3.43。
 * <p>
 * ⚠️ 中文注意：默认字体不含中文，直接写会丢字。必须用
 * {@code BaseFont.createFont("STSong-Light", "UniGB-UCS2-H", ...)}（需 asian 字体包）
 * 或嵌入 TTF。本模块用 {@link #chineseFont()} 做安全降级：拿不到中文字体就退回内置字体并提示。
 */
@Service
public class OpenPdfService {

    /** 简单场景：标题 + 段落，自动排版分页。 */
    public DocPayload simple(String title, String body) {
        Document document = new Document(PageSize.A4, 50, 50, 50, 50);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = new Font(Font.HELVETICA, 18, Font.BOLD);
            Paragraph titlePara = new Paragraph(title, titleFont);
            titlePara.setAlignment(Element.ALIGN_CENTER);
            titlePara.setSpacingAfter(16f);
            document.add(titlePara);

            Paragraph bodyPara = new Paragraph(body, new Font(Font.HELVETICA, 12));
            bodyPara.setFirstLineIndent(24f);
            document.add(bodyPara);

            document.close();
            return new DocPayload(out.toByteArray(), DocType.PDF.fileName("openpdf-simple"), DocType.PDF);
        } catch (Exception ex) {
            throw new DocException("OpenPDF 生成失败", ex);
        }
    }

    /**
     * 业务封装：带表头的明细报表——OpenPDF 最典型的业务用法。
     * <p>
     * 关键封装点：
     * <ol>
     *   <li>{@code setHeaderRows(1)}：<b>表格跨页时自动重复表头</b>，长报表必备</li>
     *   <li>{@code setWidths} 按比例分配列宽，避免内容挤压</li>
     *   <li>中文字体统一从 {@link #chineseFont()} 取，不散落各处</li>
     *   <li>空数据快速失败</li>
     * </ol>
     */
    public DocPayload exportReport(String reportTitle, List<InfoBo> rows) {
        if (rows == null || rows.isEmpty()) {
            throw new DocException("报表数据为空");
        }
        Document document = new Document(PageSize.A4, 40, 40, 50, 50);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = chineseFont(16, Font.BOLD);
            Font headFont = chineseFont(11, Font.BOLD);
            Font cellFont = chineseFont(10, Font.NORMAL);

            Paragraph title = new Paragraph(reportTitle, titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(14f);
            document.add(title);

            Paragraph summary = new Paragraph("记录数：" + rows.size(), chineseFont(10, Font.NORMAL));
            summary.setSpacingAfter(10f);
            document.add(summary);

            PdfPTable table = new PdfPTable(3);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{1f, 2f, 5f});
            table.setHeaderRows(1); // 跨页重复表头

            for (String head : new String[]{"编号", "名称", "描述"}) {
                PdfPCell cell = new PdfPCell(new Phrase(head, headFont));
                cell.setBackgroundColor(new Color(0xDD, 0xEB, 0xF7));
                cell.setPadding(6f);
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cell);
            }
            for (InfoBo bo : rows) {
                table.addCell(paddedCell(String.valueOf(bo.getId()), cellFont));
                table.addCell(paddedCell(bo.getName(), cellFont));
                table.addCell(paddedCell(bo.getDesc(), cellFont));
            }
            document.add(table);

            document.close();
            return new DocPayload(out.toByteArray(), DocType.PDF.fileName("openpdf-report"), DocType.PDF);
        } catch (Exception ex) {
            throw new DocException("OpenPDF 报表导出失败", ex);
        }
    }

    /**
     * 业务封装：读取 PDF 文本——体现「读写一体」。
     * 与 PDFBox 的提取能力重叠，简单场景用哪个都行；
     * 若项目已引 OpenPDF，就不必再为提取单独引 PDFBox。
     */
    public String extractText(byte[] pdf) {
        try {
            PdfReader reader = new PdfReader(pdf);
            try {
                PdfTextExtractor extractor = new PdfTextExtractor(reader);
                StringBuilder text = new StringBuilder();
                int pages = reader.getNumberOfPages();
                for (int i = 1; i <= pages; i++) {
                    text.append(extractor.getTextFromPage(i)).append('\n');
                }
                return text.toString();
            } finally {
                reader.close();
            }
        } catch (Exception ex) {
            throw new DocException("OpenPDF 文本提取失败", ex);
        }
    }

    public int pageCount(byte[] pdf) {
        try {
            PdfReader reader = new PdfReader(pdf);
            try {
                return reader.getNumberOfPages();
            } finally {
                reader.close();
            }
        } catch (Exception ex) {
            throw new DocException("OpenPDF 页数读取失败", ex);
        }
    }

    private PdfPCell paddedCell(String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "" : text, font));
        cell.setPadding(5f);
        return cell;
    }

    /**
     * 中文字体安全获取：优先内置 CJK 字体，失败则退回 Helvetica。
     * <p>
     * 生产环境建议把 TTF（如思源宋体）放进 resources/fonts，用
     * {@code BaseFont.createFont(path, BaseFont.IDENTITY_H, BaseFont.EMBEDDED)} 嵌入，
     * 保证任何机器上字形一致。
     */
    private Font chineseFont(float size, int style) {
        try {
            BaseFont base = BaseFont.createFont("STSong-Light", "UniGB-UCS2-H", BaseFont.NOT_EMBEDDED);
            return new Font(base, size, style);
        } catch (Exception ex) {
            return FontFactory.getFont(FontFactory.HELVETICA, size, style);
        }
    }
}