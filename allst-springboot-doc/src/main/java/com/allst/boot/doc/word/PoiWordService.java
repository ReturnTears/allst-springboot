package com.allst.boot.doc.word;

import com.allst.boot.doc.DocException;
import com.allst.boot.doc.DocPayload;
import com.allst.boot.doc.DocType;
import com.allst.boot.model.InfoBo;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.List;

/**
 * Word 方案一：Apache POI（XWPF）——简单场景。
 * <p>
 * 适合「代码里直接排版」：段落、标题、表格、图片。优点是依赖轻、无模板文件；
 * 缺点是排版逻辑和业务代码混在一起，样式一改就要动代码。
 * <p>
 * 两个方法对比着看：
 * <ul>
 *   <li>{@link #simple} —— 最小可用示例，理解 API</li>
 *   <li>{@link #exportReport} —— 业务封装：接收领域数据、统一异常、返回可下载载体</li>
 * </ul>
 */
@Service
public class PoiWordService {

    /**
     * 简单场景：一个标题 + 一段正文。
     * <p>
     * POI 的层级是 Document → Paragraph → Run。<b>样式挂在 Run 上</b>，
     * 同一段里不同文字要有不同样式，就创建多个 Run。
     */
    public DocPayload simple(String title, String body) {
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            XWPFParagraph titlePara = doc.createParagraph();
            titlePara.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun titleRun = titlePara.createRun();
            titleRun.setText(title);
            titleRun.setBold(true);
            titleRun.setFontSize(18);
            titleRun.setFontFamily("宋体");

            XWPFParagraph bodyPara = doc.createParagraph();
            bodyPara.setAlignment(ParagraphAlignment.BOTH);
            bodyPara.setIndentationFirstLine(480); // 首行缩进两字符（单位 1/20 磅）
            XWPFRun bodyRun = bodyPara.createRun();
            bodyRun.setText(body);
            bodyRun.setFontSize(12);

            doc.write(out);
            return new DocPayload(out.toByteArray(), DocType.DOCX.fileName("poi-simple"), DocType.DOCX);
        } catch (IOException ex) {
            throw new DocException("POI 生成 Word 失败", ex);
        }
    }

    /**
     * 业务封装：把业务数据导出成「标题 + 说明 + 明细表格」的报告。
     * <p>
     * 封装要点（与 simple 的差别）：
     * <ol>
     *   <li>入参是领域对象 {@code List<InfoBo>}，不是散装字符串</li>
     *   <li>表头单独建、加粗底色，数据行循环填充</li>
     *   <li>表格宽度显式设置，否则 Word 里会挤成一团</li>
     *   <li>异常统一包装 {@link DocException}，调用方不必 catch IOException</li>
     *   <li>返回 {@link DocPayload}，不依赖 Web 层，可单测</li>
     * </ol>
     */
    public DocPayload exportReport(String reportTitle, List<InfoBo> rows) {
        if (rows == null || rows.isEmpty()) {
            throw new DocException("导出数据为空，拒绝生成空报告");
        }
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            writeHeading(doc, reportTitle, 18, ParagraphAlignment.CENTER);
            writeHeading(doc, "共 " + rows.size() + " 条记录", 11, ParagraphAlignment.LEFT);

            // 表头 + 数据行，一次建好行数，避免逐行 addRow 的重复代码
            XWPFTable table = doc.createTable(rows.size() + 1, 3);
            table.setWidth("100%");
            table.setCellMargins(60, 80, 60, 80);

            XWPFTableRow header = table.getRow(0);
            setCellText(header.getCell(0), "编号", true);
            setCellText(header.getCell(1), "名称", true);
            setCellText(header.getCell(2), "描述", true);

            for (int i = 0; i < rows.size(); i++) {
                InfoBo bo = rows.get(i);
                XWPFTableRow row = table.getRow(i + 1);
                setCellText(row.getCell(0), String.valueOf(bo.getId()), false);
                setCellText(row.getCell(1), bo.getName(), false);
                setCellText(row.getCell(2), bo.getDesc(), false);
            }

            doc.write(out);
            return new DocPayload(out.toByteArray(), DocType.DOCX.fileName("poi-report"), DocType.DOCX);
        } catch (IOException ex) {
            throw new DocException("POI 导出报告失败", ex);
        }
    }

    /**
     * 深度用法：直接操作底层 CT 对象设置表格宽度。
     * <p>
     * POI 的高层 API 覆盖不到的排版（精确磅值、边框、合并单元格底纹），
     * 要下沉到 {@code org.openxmlformats.schemas} 的 CT* 对象——这也是 OOXML 的本质：
     * docx 就是一个 zip，里面是 XML。
     */
    public void applyExactTableWidth(XWPFTable table, int twentiethsOfPoint) {
        table.getCTTbl().getTblPr().getTblW().setW(BigInteger.valueOf(twentiethsOfPoint));
    }

    private void writeHeading(XWPFDocument doc, String text, int fontSize, ParagraphAlignment alignment) {
        XWPFParagraph para = doc.createParagraph();
        para.setAlignment(alignment);
        XWPFRun run = para.createRun();
        run.setText(text);
        run.setBold(true);
        run.setFontSize(fontSize);
    }

    private void setCellText(org.apache.poi.xwpf.usermodel.XWPFTableCell cell, String text, boolean bold) {
        cell.removeParagraph(0); // 默认会带一个空段落，先移除避免多一行
        XWPFParagraph para = cell.addParagraph();
        XWPFRun run = para.createRun();
        run.setText(text == null ? "" : text);
        run.setBold(bold);
        run.setFontSize(11);
    }
}