package com.allst.boot.doc.excel;

import com.allst.boot.doc.DocException;
import com.allst.boot.doc.DocPayload;
import com.allst.boot.doc.DocType;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.context.AnalysisContext;
import org.apache.fesod.sheet.read.listener.ReadListener;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Excel 方案三：Apache Fesod（孵化中）——EasyExcel 的社区演进版。
 * <p>
 * 演进脉络：<b>EasyExcel（阿里，2024 停维）→ FastExcel（原作者重构）→ Apache Fesod（2025 捐给 ASF）</b>。
 * 同一作者、同一 SAX 流式内核，Fesod 在性能、内存与稳定性上继续优化。
 * <p>
 * 迁移成本极低：<b>API 几乎一致，主要是换包名</b>
 * （{@code com.alibaba.excel} → {@code org.apache.fesod.sheet}）。
 * Fesod 还保留了 {@code org.apache.fesod.sheet.EasyExcel} 兼容入口，便于渐进迁移。
 * <p>
 * ⚠️ 依赖注意：Fesod 自带 POI 5.5.1，本模块统一用 5.2.5，
 * 已在 pom 里排除其 POI 传递依赖，避免 NoSuchMethodError 一类的冲突。
 */
@Service
public class FesodExcelService {

    /** 简单场景：与 EasyExcel 写法几乎一样，只是入口类换成 FesodSheet。 */
    public DocPayload simple(List<FesodRow> rows) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            FesodSheet.write(out, FesodRow.class).sheet("数据").doWrite(rows);
            return new DocPayload(out.toByteArray(), DocType.XLSX.fileName("fesod-simple"), DocType.XLSX);
        } catch (Exception ex) {
            throw new DocException("Fesod 写出失败", ex);
        }
    }

    /**
     * 业务封装：多 Sheet 导出——按业务维度分表。
     * <p>
     * 场景：一个 Excel 里分「本月」「上月」两个页签，或按部门分表。
     * 用同一个 writer 写多个 sheet，比生成多个文件再打包更友好。
     */
    public DocPayload exportMultiSheet(List<FesodRow> current, List<FesodRow> previous) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            org.apache.fesod.sheet.ExcelWriter writer = FesodSheet.write(out, FesodRow.class).build();
            try {
                writer.write(current, FesodSheet.writerSheet(0, "本月").build());
                writer.write(previous, FesodSheet.writerSheet(1, "上月").build());
            } finally {
                writer.finish();
            }
            return new DocPayload(out.toByteArray(), DocType.XLSX.fileName("fesod-multi"), DocType.XLSX);
        } catch (Exception ex) {
            throw new DocException("Fesod 多 Sheet 导出失败", ex);
        }
    }

    /** 业务封装：流式导入 + 分批落库，与 EasyExcel 同构。 */
    public int importStream(byte[] xlsx, int batchSize, Consumer<List<FesodRow>> batchSaver) {
        Buffer buffer = new Buffer(batchSize, batchSaver);
        try (InputStream in = new ByteArrayInputStream(xlsx)) {
            FesodSheet.read(in, FesodRow.class, buffer).sheet().doRead();
            return buffer.total;
        } catch (Exception ex) {
            throw new DocException("Fesod 导入失败", ex);
        }
    }

    /** 有状态监听器，每次导入新建，不可注册为单例 Bean。 */
    static class Buffer implements ReadListener<FesodRow> {

        private final int batchSize;
        private final Consumer<List<FesodRow>> saver;
        private final List<FesodRow> cached;
        private int total;

        Buffer(int batchSize, Consumer<List<FesodRow>> saver) {
            this.batchSize = batchSize;
            this.saver = saver;
            this.cached = new ArrayList<>(batchSize);
        }

        @Override
        public void invoke(FesodRow row, AnalysisContext context) {
            cached.add(row);
            total++;
            if (cached.size() >= batchSize) {
                flush();
            }
        }

        @Override
        public void doAfterAllAnalysed(AnalysisContext context) {
            flush();
        }

        private void flush() {
            if (cached.isEmpty()) {
                return;
            }
            saver.accept(new ArrayList<>(cached));
            cached.clear();
        }
    }
}