package com.allst.boot.doc;

import com.allst.boot.doc.excel.EasyExcelService;
import com.allst.boot.doc.excel.ExcelRow;
import com.allst.boot.doc.excel.FesodExcelService;
import com.allst.boot.doc.excel.FesodRow;
import com.allst.boot.doc.excel.PoiExcelService;
import com.allst.boot.doc.pdf.OpenPdfService;
import com.allst.boot.doc.pdf.PdfBoxService;
import com.allst.boot.doc.ppt.PoiPptService;
import com.allst.boot.doc.word.Docx4jWordService;
import com.allst.boot.doc.word.PoiTlWordService;
import com.allst.boot.doc.word.PoiWordService;
import com.allst.boot.model.InfoBo;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文档生成测试：<b>生成后再用对应库回读校验</b>，确认产物真实可用，而不只是「没抛异常」。
 * 不启动 Spring 容器，服务直接 new，跑得快且无外部依赖。
 */
class DocGenerationTest {

    private final PoiWordService poiWord = new PoiWordService();
    private final PoiTlWordService poiTlWord = new PoiTlWordService();
    private final Docx4jWordService docx4jWord = new Docx4jWordService();
    private final PoiExcelService poiExcel = new PoiExcelService();
    private final EasyExcelService easyExcel = new EasyExcelService();
    private final FesodExcelService fesodExcel = new FesodExcelService();
    private final PoiPptService poiPpt = new PoiPptService();
    private final PdfBoxService pdfBox = new PdfBoxService();
    private final OpenPdfService openPdf = new OpenPdfService();

    private static List<InfoBo> sample() {
        return Arrays.asList(bo(1, "键盘", "机械键盘"), bo(2, "鼠标", "无线鼠标"), bo(3, "显示器", "4K 显示器"));
    }

    private static InfoBo bo(int id, String name, String desc) {
        InfoBo info = new InfoBo();
        info.setId(id);
        info.setName(name);
        info.setDesc(desc);
        return info;
    }

    private static List<ExcelRow> excelRows() {
        return sample().stream().map(b -> new ExcelRow(b.getId(), b.getName(), b.getDesc()))
                .collect(Collectors.toList());
    }

    private static List<FesodRow> fesodRows() {
        return sample().stream().map(b -> new FesodRow(b.getId(), b.getName(), b.getDesc()))
                .collect(Collectors.toList());
    }

    // ---------- Word ----------

    @Test
    void poiWordSimpleIsReadableDocx() throws Exception {
        DocPayload payload = poiWord.simple("标题", "正文内容");
        assertEquals(DocType.DOCX, payload.getType());
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(payload.getContent()))) {
            String text = doc.getParagraphs().stream()
                    .map(org.apache.poi.xwpf.usermodel.XWPFParagraph::getText)
                    .collect(Collectors.joining());
            assertTrue(text.contains("标题"));
            assertTrue(text.contains("正文内容"));
        }
    }

    @Test
    void poiWordReportContainsTableRows() throws Exception {
        DocPayload payload = poiWord.exportReport("明细报告", sample());
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(payload.getContent()))) {
            assertEquals(1, doc.getTables().size());
            // 表头 + 3 行数据
            assertEquals(4, doc.getTables().get(0).getRows().size());
        }
    }

    @Test
    void poiWordRejectsEmptyData() {
        assertThrows(DocException.class, () -> poiWord.exportReport("空", List.of()));
    }

    @Test
    void poiTlRendersPlaceholder() throws Exception {
        DocPayload payload = poiTlWord.simple("李四");
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(payload.getContent()))) {
            String text = doc.getParagraphs().stream()
                    .map(org.apache.poi.xwpf.usermodel.XWPFParagraph::getText)
                    .collect(Collectors.joining());
            assertTrue(text.contains("李四"), "占位符应被替换");
            assertTrue(!text.contains("{{name}}"), "不应残留占位符");
        }
    }

    @Test
    void poiTlContractLoopsRows() throws Exception {
        DocPayload payload = poiTlWord.exportContract("HT-001", "甲公司", sample());
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(payload.getContent()))) {
            String text = doc.getParagraphs().stream()
                    .map(org.apache.poi.xwpf.usermodel.XWPFParagraph::getText)
                    .collect(Collectors.joining());
            assertTrue(text.contains("HT-001"));
            assertTrue(text.contains("甲公司"));
            // 循环行策略：表头 1 行 + 3 条数据行
            assertEquals(4, doc.getTables().get(0).getRows().size());
        }
    }

    @Test
    void docx4jReplacesPlaceholders() throws Exception {
        byte[] source = docx4jWord.buildSourceWithPlaceholders();
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("${party}", "乙公司");
        vars.put("${contractNo}", "HT-999");
        vars.put("${date}", "2026-11-28");

        DocPayload payload = docx4jWord.fillTemplate(source, vars);
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(payload.getContent()))) {
            String text = doc.getParagraphs().stream()
                    .map(org.apache.poi.xwpf.usermodel.XWPFParagraph::getText)
                    .collect(Collectors.joining());
            assertTrue(text.contains("乙公司"));
            assertTrue(text.contains("HT-999"));
            assertTrue(!text.contains("${"), "不应残留占位符");
        }
    }

    @Test
    void docx4jHeaderFooterProducesValidDocx() throws Exception {
        DocPayload payload = docx4jWord.withHeaderFooter("公文", "正文", "页眉", "页脚");
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(payload.getContent()))) {
            assertTrue(doc.getHeaderList().size() > 0, "应含页眉");
            assertTrue(doc.getFooterList().size() > 0, "应含页脚");
        }
    }

    // ---------- Excel ----------

    @Test
    void poiExcelSimpleRoundTrip() throws Exception {
        DocPayload payload = poiExcel.simple(excelRows());
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook wb =
                     new org.apache.poi.xssf.usermodel.XSSFWorkbook(new ByteArrayInputStream(payload.getContent()))) {
            org.apache.poi.ss.usermodel.Sheet sheet = wb.getSheetAt(0);
            assertEquals(3, sheet.getLastRowNum()); // 0 是表头
            assertEquals("键盘", sheet.getRow(1).getCell(1).getStringCellValue());
        }
    }

    @Test
    void poiSxssfHandlesLargeRows() throws Exception {
        List<ExcelRow> big = IntStream.range(0, 20000)
                .mapToObj(i -> new ExcelRow(i, "n" + i, "d" + i))
                .collect(Collectors.toList());
        DocPayload payload = poiExcel.exportLarge(big, 100);
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook wb =
                     new org.apache.poi.xssf.usermodel.XSSFWorkbook(new ByteArrayInputStream(payload.getContent()))) {
            assertEquals(20000, wb.getSheetAt(0).getLastRowNum());
        }
    }

    @Test
    void easyExcelWriteThenStreamReader() throws Exception {
        DocPayload payload = easyExcel.simple(excelRows());
        List<ExcelRow> collected = new ArrayList<>();
        int total = easyExcel.importStream(payload.getContent(), 2, collected::addAll);
        assertEquals(3, total);
        assertEquals(3, collected.size());
        assertEquals("键盘", collected.get(0).getName());
    }

    /** 验证分批：7 行按 3 分批 → 3 批（3+3+1），证明残余数据也被处理。 */
    @Test
    void easyExcelImportBatchesIncludingRemainder() {
        List<ExcelRow> rows = IntStream.range(0, 7)
                .mapToObj(i -> new ExcelRow(i, "n" + i, "d" + i))
                .collect(Collectors.toList());
        byte[] xlsx = easyExcel.simple(rows).getContent();

        List<Integer> batchSizes = new ArrayList<>();
        int total = easyExcel.importStream(xlsx, 3, batch -> batchSizes.add(batch.size()));

        assertEquals(7, total);
        assertEquals(Arrays.asList(3, 3, 1), batchSizes);
    }

    @Test
    void easyExcelPagedExportWritesAllPages() throws Exception {
        DocPayload payload = easyExcel.exportPaged(100, page -> {
            int from = page * 100;
            if (from >= 350) {
                return List.of();
            }
            int to = Math.min(from + 100, 350);
            return IntStream.range(from, to).mapToObj(i -> new ExcelRow(i, "n" + i, "d" + i))
                    .collect(Collectors.toList());
        });
        List<ExcelRow> collected = new ArrayList<>();
        int total = easyExcel.importStream(payload.getContent(), 200, collected::addAll);
        assertEquals(350, total);
    }

    @Test
    void fesodWriteThenStreamReader() {
        DocPayload payload = fesodExcel.simple(fesodRows());
        List<FesodRow> collected = new ArrayList<>();
        int total = fesodExcel.importStream(payload.getContent(), 2, collected::addAll);
        assertEquals(3, total);
        assertEquals("键盘", collected.get(0).getName());
    }

    @Test
    void fesodMultiSheetHasTwoSheets() throws Exception {
        DocPayload payload = fesodExcel.exportMultiSheet(fesodRows(), fesodRows());
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook wb =
                     new org.apache.poi.xssf.usermodel.XSSFWorkbook(new ByteArrayInputStream(payload.getContent()))) {
            assertEquals(2, wb.getNumberOfSheets());
            assertEquals("本月", wb.getSheetName(0));
            assertEquals("上月", wb.getSheetName(1));
        }
    }

    // ---------- PPT ----------

    @Test
    void pptSimpleHasOneSlide() throws Exception {
        DocPayload payload = poiPpt.simple("标题", "正文");
        try (XMLSlideShow ppt = new XMLSlideShow(new ByteArrayInputStream(payload.getContent()))) {
            assertEquals(1, ppt.getSlides().size());
        }
    }

    @Test
    void pptReportHasCoverPlusItemsPlusSummary() throws Exception {
        DocPayload payload = poiPpt.exportReport("汇报", sample());
        try (XMLSlideShow ppt = new XMLSlideShow(new ByteArrayInputStream(payload.getContent()))) {
            // 封面 1 + 每条 1 页(3) + 汇总表格 1 = 5
            assertEquals(5, ppt.getSlides().size());
        }
    }

    // ---------- PDF ----------

    @Test
    void pdfBoxGenerateThenExtract() {
        DocPayload payload = pdfBox.simple("Hello PDFBox");
        assertEquals(1, pdfBox.pageCount(payload.getContent()));
        assertTrue(pdfBox.extractText(payload.getContent()).contains("Hello PDFBox"));
    }

    @Test
    void openPdfGenerateThenExtract() {
        DocPayload payload = openPdf.simple("OpenPDF Title", "body text");
        assertEquals(1, openPdf.pageCount(payload.getContent()));
        assertTrue(openPdf.extractText(payload.getContent()).contains("OpenPDF Title"));
    }

    @Test
    void openPdfReportIsReadable() {
        DocPayload payload = openPdf.exportReport("明细报表", sample());
        assertTrue(payload.size() > 0);
        assertEquals(1, openPdf.pageCount(payload.getContent()));
    }

    @Test
    void pdfBoxMergeCombinesPages() {
        byte[] a = pdfBox.simple("Page A").getContent();
        byte[] b = pdfBox.simple("Page B").getContent();
        DocPayload merged = pdfBox.merge(Arrays.asList(a, b));
        assertEquals(2, pdfBox.pageCount(merged.getContent()));
    }

    @Test
    void pdfBoxSplitTakesRange() {
        byte[] a = pdfBox.simple("A").getContent();
        byte[] b = pdfBox.simple("B").getContent();
        byte[] merged = pdfBox.merge(Arrays.asList(a, b)).getContent();

        DocPayload part = pdfBox.split(merged, 2, 2);
        assertEquals(1, pdfBox.pageCount(part.getContent()));
        assertTrue(pdfBox.extractText(part.getContent()).contains("B"));
    }

    @Test
    void pdfBoxRejectsInvalidPageRange() {
        byte[] a = pdfBox.simple("A").getContent();
        assertThrows(DocException.class, () -> pdfBox.split(a, 1, 5));
    }

    /** 交叉验证：OpenPDF 生成的 PDF 能被 PDFBox 读取，说明两个库产物互通。 */
    @Test
    void openPdfOutputReadableByPdfBox() {
        byte[] pdf = openPdf.simple("Cross Check", "content").getContent();
        assertTrue(pdfBox.extractText(pdf).contains("Cross Check"));
    }
}