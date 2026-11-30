package com.allst.boot.doc.excel;

import com.allst.boot.doc.DocException;
import com.allst.boot.doc.DocPayload;
import com.allst.boot.doc.DocType;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * Excel 方案一：Apache POI——小文件场景。
 * <p>
 * <b>关键是分清三个 Workbook 实现</b>：
 * <ul>
 *   <li>{@code HSSFWorkbook} —— .xls（Excel 97-2003），最多 65536 行</li>
 *   <li>{@code XSSFWorkbook} —— .xlsx，<b>全量驻留内存</b>，几万行就可能 OOM</li>
 *   <li>{@code SXSSFWorkbook} —— .xlsx 流式写，只在内存保留滑动窗口内的行，其余刷盘</li>
 * </ul>
 * 所以「POI 只能处理小文件」这句话准确说是：<b>XSSF 只适合小文件，SXSSF 可以写大文件</b>。
 * 但 SXSSF 只能写不能随机读，读大文件仍应交给 EasyExcel/Fesod 的 SAX 流式解析。
 */
@Service
public class PoiExcelService {

    /** 简单场景：XSSF 全内存写，适合几百到几千行。 */
    public DocPayload simple(List<ExcelRow> rows) {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            writeSheet(workbook, rows, "数据");
            workbook.write(out);
            return new DocPayload(out.toByteArray(), DocType.XLSX.fileName("poi-simple"), DocType.XLSX);
        } catch (IOException ex) {
            throw new DocException("POI 生成 Excel 失败", ex);
        }
    }

    /**
     * 业务封装：SXSSF 流式导出，适合十万级以上。
     * <p>
     * {@code rowAccessWindowSize=100} 表示内存只留最近 100 行，超出的自动写临时文件。
     * <b>必须调 {@code dispose()}</b> 清理临时文件，否则磁盘会残留（这是 SXSSF 最常见的坑）。
     * <p>
     * 另一个坑：SXSSF 下 {@code autoSizeColumn} 只能对窗口内的行生效，
     * 大数据量时应显式 {@code setColumnWidth}，别用自动列宽。
     */
    public DocPayload exportLarge(List<ExcelRow> rows, int rowAccessWindowSize) {
        if (rows == null || rows.isEmpty()) {
            throw new DocException("导出数据为空");
        }
        SXSSFWorkbook workbook = new SXSSFWorkbook(rowAccessWindowSize);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            workbook.setCompressTempFiles(true);
            writeSheet(workbook, rows, "大数据导出");
            workbook.write(out);
            return new DocPayload(out.toByteArray(), DocType.XLSX.fileName("poi-large"), DocType.XLSX);
        } catch (IOException ex) {
            throw new DocException("POI 流式导出失败", ex);
        } finally {
            workbook.dispose(); // 清理磁盘临时文件，务必执行
            try {
                workbook.close();
            } catch (IOException ignored) {
                // 关闭失败不影响已生成的字节
            }
        }
    }

    /** 表头样式 + 数据行，两种 Workbook 共用（面向 Sheet/Row/Cell 接口编程）。 */
    private void writeSheet(Workbook workbook, List<ExcelRow> rows, String sheetName) {
        Sheet sheet = workbook.createSheet(sheetName);
        sheet.setColumnWidth(0, 12 * 256);
        sheet.setColumnWidth(1, 20 * 256);
        sheet.setColumnWidth(2, 50 * 256);

        CellStyle headerStyle = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        headerStyle.setFont(font);
        headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        Row header = sheet.createRow(0);
        String[] titles = {"编号", "名称", "描述"};
        for (int i = 0; i < titles.length; i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(titles[i]);
            cell.setCellStyle(headerStyle);
        }

        int rowIdx = 1;
        for (ExcelRow data : rows) {
            Row row = sheet.createRow(rowIdx++);
            row.createCell(0).setCellValue(data.getId() == null ? 0 : data.getId());
            row.createCell(1).setCellValue(data.getName() == null ? "" : data.getName());
            row.createCell(2).setCellValue(data.getDesc() == null ? "" : data.getDesc());
        }
    }
}