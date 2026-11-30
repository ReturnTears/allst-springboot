package com.allst.boot.doc.web;

import com.allst.boot.doc.DocPayload;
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
import com.allst.boot.service.InfoService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * 文档操作 API。每个库两个入口：{@code /simple} 演示最小用法，{@code /report} 演示业务封装。
 * <p>
 * 控制器保持极薄：只做参数绑定 + 调服务 + 包下载响应，不含任何文档库 API。
 * 这样服务层可脱离 Web 单测，也让「换库」不影响接口契约。
 */
@RestController
@RequestMapping("/api/doc")
public class DocApiController {

    private final InfoService infoService;
    private final PoiWordService poiWord;
    private final PoiTlWordService poiTlWord;
    private final Docx4jWordService docx4jWord;
    private final PoiExcelService poiExcel;
    private final EasyExcelService easyExcel;
    private final FesodExcelService fesodExcel;
    private final PoiPptService poiPpt;
    private final PdfBoxService pdfBox;
    private final OpenPdfService openPdf;

    public DocApiController(InfoService infoService, PoiWordService poiWord, PoiTlWordService poiTlWord,
                            Docx4jWordService docx4jWord, PoiExcelService poiExcel, EasyExcelService easyExcel,
                            FesodExcelService fesodExcel, PoiPptService poiPpt, PdfBoxService pdfBox,
                            OpenPdfService openPdf) {
        this.infoService = infoService;
        this.poiWord = poiWord;
        this.poiTlWord = poiTlWord;
        this.docx4jWord = docx4jWord;
        this.poiExcel = poiExcel;
        this.easyExcel = easyExcel;
        this.fesodExcel = fesodExcel;
        this.poiPpt = poiPpt;
        this.pdfBox = pdfBox;
        this.openPdf = openPdf;
    }

    // ---------------- Word ----------------

    @GetMapping("/word/poi/simple")
    public ResponseEntity<byte[]> wordPoiSimple(@RequestParam(defaultValue = "POI 简单示例") String title) {
        return DocDownloads.of(poiWord.simple(title, "这是用 Apache POI 直接排版生成的正文段落。"));
    }

    @GetMapping("/word/poi/report")
    public ResponseEntity<byte[]> wordPoiReport() {
        return DocDownloads.of(poiWord.exportReport("业务明细报告（POI）", infoService.getInfoList()));
    }

    @GetMapping("/word/poitl/simple")
    public ResponseEntity<byte[]> wordPoiTlSimple(@RequestParam(defaultValue = "张三") String name) {
        return DocDownloads.of(poiTlWord.simple(name));
    }

    @GetMapping("/word/poitl/contract")
    public ResponseEntity<byte[]> wordPoiTlContract(@RequestParam(defaultValue = "HT-2026-001") String contractNo,
                                                    @RequestParam(defaultValue = "示例科技有限公司") String party) {
        return DocDownloads.of(poiTlWord.exportContract(contractNo, party, infoService.getInfoList()));
    }

    @GetMapping("/word/docx4j/fill")
    public ResponseEntity<byte[]> wordDocx4jFill(@RequestParam(defaultValue = "示例科技有限公司") String party) {
        byte[] source = docx4jWord.buildSourceWithPlaceholders();
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("${party}", party);
        vars.put("${contractNo}", "HT-2026-001");
        vars.put("${date}", "2026-11-28");
        return DocDownloads.of(docx4jWord.fillTemplate(source, vars));
    }

    @GetMapping("/word/docx4j/official")
    public ResponseEntity<byte[]> wordDocx4jOfficial() {
        return DocDownloads.of(docx4jWord.withHeaderFooter("正式公文",
                "本文档带页眉页脚，由 docx4j 操作 OOXML 结构生成。", "示例科技 · 内部文件", "第 1 页"));
    }

    // ---------------- Excel ----------------

    @GetMapping("/excel/poi/simple")
    public ResponseEntity<byte[]> excelPoiSimple() {
        return DocDownloads.of(poiExcel.simple(excelRows()));
    }

    /** 大文件导出：rows 参数控制行数，便于对比 XSSF 与 SXSSF 的内存表现。 */
    @GetMapping("/excel/poi/large")
    public ResponseEntity<byte[]> excelPoiLarge(@RequestParam(defaultValue = "50000") int rows) {
        List<ExcelRow> data = IntStream.range(0, rows)
                .mapToObj(i -> new ExcelRow(i, "名称-" + i, "描述-" + i))
                .collect(Collectors.toList());
        return DocDownloads.of(poiExcel.exportLarge(data, 100));
    }

    @GetMapping("/excel/easyexcel/simple")
    public ResponseEntity<byte[]> excelEasySimple() {
        return DocDownloads.of(easyExcel.simple(excelRows()));
    }

    /** 分页导出：模拟边查库边写，内存只留一批。 */
    @GetMapping("/excel/easyexcel/paged")
    public ResponseEntity<byte[]> excelEasyPaged(@RequestParam(defaultValue = "20000") int total,
                                                 @RequestParam(defaultValue = "2000") int pageSize) {
        DocPayload payload = easyExcel.exportPaged(pageSize, page -> {
            int from = page * pageSize;
            if (from >= total) {
                return List.of();
            }
            int to = Math.min(from + pageSize, total);
            return IntStream.range(from, to)
                    .mapToObj(i -> new ExcelRow(i, "名称-" + i, "描述-" + i))
                    .collect(Collectors.toList());
        });
        return DocDownloads.of(payload);
    }

    @GetMapping("/excel/fesod/simple")
    public ResponseEntity<byte[]> excelFesodSimple() {
        return DocDownloads.of(fesodExcel.simple(fesodRows()));
    }

    @GetMapping("/excel/fesod/multi")
    public ResponseEntity<byte[]> excelFesodMulti() {
        return DocDownloads.of(fesodExcel.exportMultiSheet(fesodRows(), fesodRows()));
    }

    /** 导入：上传 xlsx，流式读取并分批处理，返回统计。 */
    @PostMapping("/excel/easyexcel/import")
    public Map<String, Object> excelImport(@RequestParam("file") MultipartFile file,
                                           @RequestParam(defaultValue = "500") int batchSize) throws IOException {
        int[] batches = {0};
        int total = easyExcel.importStream(file.getBytes(), batchSize, batch -> batches[0]++);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("totalRows", total);
        result.put("batches", batches[0]);
        result.put("batchSize", batchSize);
        return result;
    }

    // ---------------- PPT ----------------

    @GetMapping("/ppt/poi/simple")
    public ResponseEntity<byte[]> pptSimple(@RequestParam(defaultValue = "POI XSLF 示例") String title) {
        return DocDownloads.of(poiPpt.simple(title, "仅适合简单场景：文字、表格、图片。"));
    }

    @GetMapping("/ppt/poi/report")
    public ResponseEntity<byte[]> pptReport() {
        return DocDownloads.of(poiPpt.exportReport("业务汇报（自动生成）", infoService.getInfoList()));
    }

    // ---------------- PDF ----------------

    @GetMapping("/pdf/pdfbox/simple")
    public ResponseEntity<byte[]> pdfBoxSimple(@RequestParam(defaultValue = "Hello PDFBox 3.x") String text) {
        return DocDownloads.of(pdfBox.simple(text));
    }

    @GetMapping("/pdf/openpdf/simple")
    public ResponseEntity<byte[]> openPdfSimple() {
        return DocDownloads.of(openPdf.simple("OpenPDF 示例", "OpenPDF 有段落与表格概念，自动换行分页。"));
    }

    @GetMapping("/pdf/openpdf/report")
    public ResponseEntity<byte[]> openPdfReport() {
        return DocDownloads.of(openPdf.exportReport("业务明细报表（OpenPDF）", infoService.getInfoList()));
    }

    /** 提取上传 PDF 的文本，体现 PDFBox 的强项。 */
    @PostMapping("/pdf/pdfbox/extract")
    public Map<String, Object> pdfExtract(@RequestParam("file") MultipartFile file) throws IOException {
        byte[] bytes = file.getBytes();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("pages", pdfBox.pageCount(bytes));
        result.put("text", pdfBox.extractText(bytes));
        return result;
    }

    private List<ExcelRow> excelRows() {
        return infoService.getInfoList().stream()
                .map(bo -> new ExcelRow(bo.getId(), bo.getName(), bo.getDesc()))
                .collect(Collectors.toList());
    }

    private List<FesodRow> fesodRows() {
        return infoService.getInfoList().stream()
                .map(bo -> new FesodRow(bo.getId(), bo.getName(), bo.getDesc()))
                .collect(Collectors.toList());
    }
}