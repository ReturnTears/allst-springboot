package com.allst.boot.doc.ppt;

import com.allst.boot.doc.DocException;
import com.allst.boot.doc.DocPayload;
import com.allst.boot.doc.DocType;
import com.allst.boot.model.InfoBo;
import org.apache.poi.sl.usermodel.TextParagraph;
import org.apache.poi.xslf.usermodel.SlideLayout;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFSlideLayout;
import org.apache.poi.xslf.usermodel.XSLFSlideMaster;
import org.apache.poi.xslf.usermodel.XSLFTable;
import org.apache.poi.xslf.usermodel.XSLFTableCell;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextRun;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * PPT：Apache POI XSLF——<b>仅适合简单场景</b>。
 * <p>
 * 能力边界要说清楚：XSLF 能做「新建幻灯片、填文字、画表格、插图片」，
 * 但<b>复杂动画、切换效果、SmartArt、图表联动基本做不了</b>，
 * 且对母版/占位符的支持不如 PowerPoint 本身完整。
 * <p>
 * 因此定位是：<b>数据驱动的批量简单汇报页</b>（如每周自动生成 N 页指标页）。
 * 需要精美设计时，正确做法是「设计师做好模板 pptx，代码只替换文字」，
 * 而不是用代码从零画版面。
 */
@Service
public class PoiPptService {

    private static final Dimension PAGE = new Dimension(960, 540); // 16:9

    /** 简单场景：一页标题 + 一段正文。 */
    public DocPayload simple(String title, String body) {
        try (XMLSlideShow ppt = new XMLSlideShow();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ppt.setPageSize(PAGE);
            XSLFSlide slide = ppt.createSlide();

            XSLFTextBox titleBox = slide.createTextBox();
            titleBox.setAnchor(new Rectangle2D.Double(50, 40, 860, 60));
            XSLFTextRun titleRun = titleBox.addNewTextParagraph().addNewTextRun();
            titleRun.setText(title);
            titleRun.setFontSize(32.0);
            titleRun.setBold(true);

            XSLFTextBox bodyBox = slide.createTextBox();
            bodyBox.setAnchor(new Rectangle2D.Double(50, 130, 860, 340));
            bodyBox.setWordWrap(true);
            XSLFTextRun bodyRun = bodyBox.addNewTextParagraph().addNewTextRun();
            bodyRun.setText(body);
            bodyRun.setFontSize(18.0);

            ppt.write(out);
            return new DocPayload(out.toByteArray(), DocType.PPTX.fileName("poi-simple"), DocType.PPTX);
        } catch (IOException ex) {
            throw new DocException("POI 生成 PPT 失败", ex);
        }
    }

    /**
     * 业务封装：把业务数据生成「封面 + 每条数据一页」的汇报稿。
     * <p>
     * 封装要点：
     * <ol>
     *   <li>用母版版式（{@link SlideLayout#TITLE}）而非全手画，保证风格统一</li>
     *   <li>坐标抽成常量，改布局只改一处</li>
     *   <li>数据为空时快速失败，不产出空稿</li>
     * </ol>
     */
    public DocPayload exportReport(String reportTitle, List<InfoBo> items) {
        if (items == null || items.isEmpty()) {
            throw new DocException("汇报数据为空");
        }
        try (XMLSlideShow ppt = new XMLSlideShow();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ppt.setPageSize(PAGE);

            // 封面：优先用母版版式，取不到再退回空白页
            XSLFSlide cover = createWithTitleLayout(ppt);
            fillTitle(cover, reportTitle, "共 " + items.size() + " 项 · 自动生成");

            for (InfoBo item : items) {
                XSLFSlide slide = ppt.createSlide();
                XSLFTextBox box = slide.createTextBox();
                box.setAnchor(new Rectangle2D.Double(50, 40, 860, 50));
                XSLFTextRun run = box.addNewTextParagraph().addNewTextRun();
                run.setText(item.getName());
                run.setFontSize(26.0);
                run.setBold(true);
                run.setFontColor(new Color(0x1F, 0x4E, 0x79));

                XSLFTextBox desc = slide.createTextBox();
                desc.setAnchor(new Rectangle2D.Double(50, 120, 860, 360));
                desc.setWordWrap(true);
                XSLFTextParagraph para = desc.addNewTextParagraph();
                para.setTextAlign(TextParagraph.TextAlign.LEFT);
                XSLFTextRun descRun = para.addNewTextRun();
                descRun.setText(item.getDesc());
                descRun.setFontSize(16.0);
            }

            // 汇总表格页
            XSLFSlide tableSlide = ppt.createSlide();
            XSLFTable table = tableSlide.createTable();
            table.setAnchor(new Rectangle2D.Double(50, 60, 860, 400));
            org.apache.poi.xslf.usermodel.XSLFTableRow header = table.addRow();
            for (String title : new String[]{"编号", "名称", "描述"}) {
                XSLFTableCell cell = header.addCell();
                cell.setText(title);
                cell.setFillColor(new Color(0xDD, 0xEB, 0xF7));
            }
            for (InfoBo item : items) {
                org.apache.poi.xslf.usermodel.XSLFTableRow row = table.addRow();
                row.addCell().setText(String.valueOf(item.getId()));
                row.addCell().setText(item.getName());
                row.addCell().setText(item.getDesc());
            }
            table.setColumnWidth(0, 80);
            table.setColumnWidth(1, 180);
            table.setColumnWidth(2, 600);

            ppt.write(out);
            return new DocPayload(out.toByteArray(), DocType.PPTX.fileName("poi-report"), DocType.PPTX);
        } catch (IOException ex) {
            throw new DocException("POI 导出汇报稿失败", ex);
        }
    }

    private XSLFSlide createWithTitleLayout(XMLSlideShow ppt) {
        for (XSLFSlideMaster master : ppt.getSlideMasters()) {
            XSLFSlideLayout layout = master.getLayout(SlideLayout.TITLE);
            if (layout != null) {
                return ppt.createSlide(layout);
            }
        }
        return ppt.createSlide();
    }

    private void fillTitle(XSLFSlide slide, String title, String subtitle) {
        XSLFTextShape titleShape = slide.getPlaceholder(0);
        if (titleShape != null) {
            titleShape.setText(title);
        } else {
            XSLFTextBox box = slide.createTextBox();
            box.setAnchor(new Rectangle2D.Double(50, 180, 860, 80));
            XSLFTextRun run = box.addNewTextParagraph().addNewTextRun();
            run.setText(title);
            run.setFontSize(36.0);
            run.setBold(true);
        }
        XSLFTextShape subShape = slide.getPlaceholder(1);
        if (subShape != null) {
            subShape.setText(subtitle);
        } else {
            XSLFTextBox box = slide.createTextBox();
            box.setAnchor(new Rectangle2D.Double(50, 280, 860, 50));
            box.addNewTextParagraph().addNewTextRun().setText(subtitle);
        }
    }
}