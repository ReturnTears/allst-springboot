package com.allst.boot.doc.word;

import com.allst.boot.doc.DocException;
import com.allst.boot.doc.DocPayload;
import com.allst.boot.doc.DocType;
import com.allst.boot.model.InfoBo;
import com.deepoove.poi.XWPFTemplate;
import com.deepoove.poi.config.Configure;
import com.deepoove.poi.data.RowRenderData;
import com.deepoove.poi.data.Rows;
import com.deepoove.poi.data.TableRenderData;
import com.deepoove.poi.data.Tables;
import com.deepoove.poi.plugin.table.LoopRowTableRenderPolicy;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Word 方案二：poi-tl——模板渲染，<b>业务项目首选</b>。
 * <p>
 * 核心思想：<b>样式交给 Word 模板，代码只负责填数据</b>。
 * 美工/业务同事直接在 docx 里写 {@code {{title}}}、{@code {{#list}}} 占位符，
 * 改样式不用改代码、不用重新发版——这是它相比裸 POI 最大的价值。
 * <p>
 * 常用语法：
 * <ul>
 *   <li>{@code {{name}}} 文本</li>
 *   <li>{@code {{@img}}} 图片</li>
 *   <li>{@code {{#table}}} 表格</li>
 *   <li>{@code {{*list}}} 列表</li>
 *   <li>{@code {{?cond}}...{{/cond}}} 条件块</li>
 * </ul>
 */
@Service
public class PoiTlWordService {

    /**
     * 简单场景：渲染一个文本占位符。
     * <p>
     * 模板从内存来（{@link #buildTemplate}），真实项目里通常放
     * {@code src/main/resources/templates/xxx.docx}，用 ClassPathResource 读。
     */
    public DocPayload simple(String name) {
        Map<String, Object> data = new HashMap<>();
        data.put("name", name);
        return render(buildTemplate("你好，{{name}}！欢迎使用 poi-tl 模板渲染。"), data, "poitl-simple");
    }

    /**
     * 业务封装：合同/报告类导出——头部字段 + 明细表格循环行。
     * <p>
     * {@link LoopRowTableRenderPolicy} 是关键：模板里只需画<b>一行</b>样板行，
     * 写上 {@code {{rows}}} 和 {@code [name]} 之类的字段占位，
     * 渲染时按数据条数自动复制该行。比裸 POI 手动 createTable + 循环填格子干净得多。
     */
    public DocPayload exportContract(String contractNo, String party, List<InfoBo> items) {
        if (items == null || items.isEmpty()) {
            throw new DocException("明细为空，拒绝生成合同");
        }

        // 表格循环行策略：绑定到模板里的 {{rows}} 标签
        LoopRowTableRenderPolicy policy = new LoopRowTableRenderPolicy();
        Configure configure = Configure.builder().bind("rows", policy).build();

        List<Map<String, Object>> rows = items.stream().map(bo -> {
            Map<String, Object> row = new HashMap<>();
            row.put("id", bo.getId());
            row.put("name", bo.getName());
            row.put("desc", bo.getDesc());
            return row;
        }).collect(Collectors.toList());

        Map<String, Object> data = new HashMap<>();
        data.put("contractNo", contractNo);
        data.put("party", party);
        data.put("total", items.size());
        data.put("rows", rows);

        byte[] template = buildContractTemplate();
        return render(template, data, "poitl-contract", configure);
    }

    /**
     * 业务封装：静态表格（表头固定、数据整体传入）。
     * 与循环行的区别：这里用 {@code {{#table}}} 一次性渲染整张表，适合行列都动态的场景。
     */
    public DocPayload exportTable(String title, List<InfoBo> items) {
        RowRenderData header = Rows.of("编号", "名称", "描述").textBold().center().create();
        List<RowRenderData> body = items.stream()
                .map(bo -> Rows.of(String.valueOf(bo.getId()), bo.getName(), bo.getDesc()).center().create())
                .collect(Collectors.toList());
        Tables.TableBuilder builder = Tables.of(header);
        for (RowRenderData row : body) {
            builder.addRow(row);
        }
        TableRenderData table = builder.create();

        Map<String, Object> data = new HashMap<>();
        data.put("title", title);
        data.put("table", table);
        return render(buildTemplate("{{title}}\n{{#table}}"), data, "poitl-table");
    }

    /** 统一渲染入口：所有异常收敛成 DocException，资源用 try-with-resources 关闭。 */
    private DocPayload render(byte[] template, Map<String, Object> data, String baseName) {
        return render(template, data, baseName, Configure.builder().build());
    }

    private DocPayload render(byte[] template, Map<String, Object> data, String baseName, Configure configure) {
        try (InputStream in = new ByteArrayInputStream(template);
             XWPFTemplate tpl = XWPFTemplate.compile(in, configure).render(data);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            tpl.write(out);
            return new DocPayload(out.toByteArray(), DocType.DOCX.fileName(baseName), DocType.DOCX);
        } catch (IOException ex) {
            throw new DocException("poi-tl 渲染失败: " + baseName, ex);
        }
    }

    /**
     * 用 POI 现造一个模板（演示用，让本模块无需外部模板文件即可跑通）。
     * <p>
     * <b>真实项目不要这样</b>：应该把设计好的 docx 放进 resources/templates 下读取，
     * 那才是「样式与代码分离」的意义所在。这里现造只是为了示例自包含、可单测。
     */
    private byte[] buildTemplate(String text) {
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFParagraph para = doc.createParagraph();
            XWPFRun run = para.createRun();
            run.setText(text);
            doc.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new DocException("构造模板失败", ex);
        }
    }

    /** 构造带表格循环行的合同模板。 */
    private byte[] buildContractTemplate() {
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            XWPFParagraph head = doc.createParagraph();
            head.createRun().setText("合同编号：{{contractNo}}");
            XWPFParagraph partyPara = doc.createParagraph();
            partyPara.createRun().setText("甲方：{{party}}    明细共 {{total}} 条");

            // LoopRowTableRenderPolicy 要求：循环标签 {{rows}} 独占一行（该行会被删除），
            // 紧随其后的那一行才是被复制的样板行，用 [字段] 引用数据。
            org.apache.poi.xwpf.usermodel.XWPFTable table = doc.createTable(3, 3);
            table.getRow(0).getCell(0).setText("编号");
            table.getRow(0).getCell(1).setText("名称");
            table.getRow(0).getCell(2).setText("描述");
            table.getRow(1).getCell(0).setText("{{rows}}");
            table.getRow(2).getCell(0).setText("[id]");
            table.getRow(2).getCell(1).setText("[name]");
            table.getRow(2).getCell(2).setText("[desc]");

            doc.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new DocException("构造合同模板失败", ex);
        }
    }
}