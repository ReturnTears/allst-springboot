package com.allst.boot.doc.excel;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.read.listener.ReadListener;
import com.allst.boot.doc.DocException;
import com.allst.boot.doc.DocPayload;
import com.allst.boot.doc.DocType;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Excel 方案二：EasyExcel——大文件首选（SAX 流式）。
 * <p>
 * 与 POI 的本质差别：<b>POI 把整个工作簿建成对象树，EasyExcel 用 SAX 一行一行读</b>，
 * 内存占用与文件行数基本无关。百万行导入不会 OOM，这是它在业务系统里的核心价值。
 * <p>
 * ⚠️ EasyExcel 已于 2024 年宣布停止维护，演进路线是
 * EasyExcel → FastExcel → <b>Apache Fesod</b>（见 {@link FesodExcelService}）。
 * 存量项目可继续用，新项目建议直接上 Fesod。
 */
@Service
public class EasyExcelService {

    /** 简单场景：一行代码写出。 */
    public DocPayload simple(List<ExcelRow> rows) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            EasyExcel.write(out, ExcelRow.class).sheet("数据").doWrite(rows);
            return new DocPayload(out.toByteArray(), DocType.XLSX.fileName("easyexcel-simple"), DocType.XLSX);
        } catch (Exception ex) {
            throw new DocException("EasyExcel 写出失败", ex);
        }
    }

    /**
     * 业务封装：分批写出，避免一次性把百万条数据装进 List。
     * <p>
     * 真实场景是「边查库边写」：每次取 batchSize 条，写一批，内存里始终只有一批。
     * 这里用 {@code DataSource} 回调模拟分页取数，调用方传入「第几页 → 数据」的函数。
     *
     * @param pageSize  每批条数
     * @param pageFetcher 分页取数函数，返回空列表表示取完
     */
    public DocPayload exportPaged(int pageSize, java.util.function.IntFunction<List<ExcelRow>> pageFetcher) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            com.alibaba.excel.ExcelWriter writer = EasyExcel.write(out, ExcelRow.class).build();
            try {
                com.alibaba.excel.write.metadata.WriteSheet sheet =
                        EasyExcel.writerSheet("分页导出").build();
                int page = 0;
                while (true) {
                    List<ExcelRow> batch = pageFetcher.apply(page);
                    if (batch == null || batch.isEmpty()) {
                        break;
                    }
                    writer.write(batch, sheet);
                    page++;
                }
            } finally {
                writer.finish(); // 必须 finish，否则文件损坏
            }
            return new DocPayload(out.toByteArray(), DocType.XLSX.fileName("easyexcel-paged"), DocType.XLSX);
        } catch (Exception ex) {
            throw new DocException("EasyExcel 分页导出失败", ex);
        }
    }

    /**
     * 业务封装：流式导入 + 分批落库。
     * <p>
     * {@link ReadListener} 是核心：<b>每读一行回调一次 invoke</b>，
     * 攒够 batchSize 就批量入库并清空缓存，全程内存只留一批。
     * <p>
     * ⚠️ 常见错误：在 listener 里把所有行 add 进一个 List 最后统一处理——
     * 那等于把流式退化成全量加载，百万行照样 OOM。
     */
    public int importStream(byte[] xlsx, int batchSize, Consumer<List<ExcelRow>> batchSaver) {
        BatchImportListener listener = new BatchImportListener(batchSize, batchSaver);
        try (InputStream in = new ByteArrayInputStream(xlsx)) {
            EasyExcel.read(in, ExcelRow.class, listener).sheet().doRead();
            return listener.getTotal();
        } catch (Exception ex) {
            throw new DocException("EasyExcel 导入失败", ex);
        }
    }

    /**
     * 分批导入监听器。<b>不要注册成 Spring Bean</b>——它有状态（缓存列表），
     * 每次导入必须 new 一个，否则并发请求会互相污染。
     */
    static class BatchImportListener implements ReadListener<ExcelRow> {

        private final int batchSize;
        private final Consumer<List<ExcelRow>> saver;
        private final List<ExcelRow> buffer;
        private int total;

        BatchImportListener(int batchSize, Consumer<List<ExcelRow>> saver) {
            this.batchSize = batchSize;
            this.saver = saver;
            this.buffer = new ArrayList<>(batchSize);
        }

        @Override
        public void invoke(ExcelRow row, AnalysisContext context) {
            buffer.add(row);
            total++;
            if (buffer.size() >= batchSize) {
                flush();
            }
        }

        @Override
        public void doAfterAllAnalysed(AnalysisContext context) {
            flush(); // 收尾：不足一批的残余数据也要落库
        }

        private void flush() {
            if (buffer.isEmpty()) {
                return;
            }
            saver.accept(new ArrayList<>(buffer));
            buffer.clear();
        }

        int getTotal() {
            return total;
        }
    }
}