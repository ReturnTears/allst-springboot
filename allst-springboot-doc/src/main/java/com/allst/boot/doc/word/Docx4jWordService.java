package com.allst.boot.doc.word;

import com.allst.boot.doc.DocException;
import com.allst.boot.doc.DocPayload;
import com.allst.boot.doc.DocType;
import org.docx4j.openpackaging.packages.WordprocessingMLPackage;
import org.docx4j.openpackaging.parts.WordprocessingML.MainDocumentPart;
import org.docx4j.wml.ObjectFactory;
import org.docx4j.wml.P;
import org.docx4j.wml.R;
import org.docx4j.wml.Text;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Word 方案三：docx4j——深度操作 docx。
 * <p>
 * 定位与前两者不同：<b>它把 docx 完整映射成 JAXB 对象树</b>，能精确操作 OOXML 的每个节点。
 * 适合「处理别人给的文档」：批量替换占位符、改页眉页脚、合并文档、抽取结构。
 * <p>
 * 代价是 API 冗长（一个段落要 P → R → Text 三层），且依赖重（JAXB）。
 * 简单生成用 POI，模板渲染用 poi-tl，<b>只有需要深度改结构时才用 docx4j</b>。
 */
@Service
public class Docx4jWordService {

    private static final ObjectFactory FACTORY = new ObjectFactory();

    /** 简单场景：创建带标题样式的文档。 */
    public DocPayload simple(String title, String body) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
            MainDocumentPart main = pkg.getMainDocumentPart();
            main.addStyledParagraphOfText("Title", title);
            main.addParagraphOfText(body);
            pkg.save(out);
            return new DocPayload(out.toByteArray(), DocType.DOCX.fileName("docx4j-simple"), DocType.DOCX);
        } catch (Exception ex) {
            throw new DocException("docx4j 生成失败", ex);
        }
    }

    /**
     * 业务封装：<b>占位符批量替换</b>——docx4j 最有价值的场景。
     * <p>
     * 与 poi-tl 的区别：poi-tl 要求占位符是它规定的 {@code {{}}} 语法且编译期解析；
     * docx4j 是<b>遍历已有文档的文本节点做替换</b>，能处理任意约定的占位符
     * （如老系统遗留的 {@code ${field}}、{@code 【字段】}），且保留原文档全部样式。
     * <p>
     * ⚠️ OOXML 的经典坑：<b>一个占位符可能被 Word 拆进多个 Run</b>
     * （比如拼写检查、格式微调会把 {@code ${name}} 拆成 {@code ${na} + {@code me}}）。
     * 逐 Run 替换会漏。这里的做法是<b>按段落聚合文本再替换</b>，见 {@link #replaceInParagraph}。
     */
    public DocPayload fillTemplate(byte[] sourceDocx, Map<String, String> variables) {
        if (sourceDocx == null || sourceDocx.length == 0) {
            throw new DocException("源文档为空");
        }
        try (ByteArrayInputStream in = new ByteArrayInputStream(sourceDocx);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            WordprocessingMLPackage pkg = WordprocessingMLPackage.load(in);
            MainDocumentPart main = pkg.getMainDocumentPart();

            // 取出所有段落节点（含表格内的），逐个做聚合替换
            List<Object> paragraphs = main.getJAXBNodesViaXPath("//w:p", true);
            for (Object node : paragraphs) {
                if (node instanceof P) {
                    replaceInParagraph((P) node, variables);
                }
            }
            pkg.save(out);
            return new DocPayload(out.toByteArray(), DocType.DOCX.fileName("docx4j-filled"), DocType.DOCX);
        } catch (Exception ex) {
            throw new DocException("docx4j 占位符替换失败", ex);
        }
    }

    /**
     * 业务封装：生成带页眉页脚的正式公文。
     * 页眉页脚在 OOXML 里是独立的 Part，POI 也能做但 API 更绕，docx4j 更直接。
     */
    public DocPayload withHeaderFooter(String title, String body, String headerText, String footerText) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
            MainDocumentPart main = pkg.getMainDocumentPart();
            main.addStyledParagraphOfText("Title", title);
            main.addParagraphOfText(body);

            // 页眉：建 Part → 填内容 → 挂到主文档关系 → 在 sectPr 里引用关系 id
            org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart headerPart =
                    new org.docx4j.openpackaging.parts.WordprocessingML.HeaderPart();
            headerPart.getContent().add(paragraphOf(headerText));
            org.docx4j.relationships.Relationship headerRel = main.addTargetPart(headerPart);

            org.docx4j.openpackaging.parts.WordprocessingML.FooterPart footerPart =
                    new org.docx4j.openpackaging.parts.WordprocessingML.FooterPart();
            footerPart.getContent().add(paragraphOf(footerText));
            org.docx4j.relationships.Relationship footerRel = main.addTargetPart(footerPart);

            // 注意：HdrFtrRef 是枚举（DEFAULT/EVEN/FIRST）；
            // 引用节点用工厂的 createHeaderReference/createFooterReference，它们继承 CTRel 并带 type 属性
            org.docx4j.wml.SectPr sectPr = FACTORY.createSectPr();

            org.docx4j.wml.HeaderReference headerRef = FACTORY.createHeaderReference();
            headerRef.setId(headerRel.getId());
            headerRef.setType(org.docx4j.wml.HdrFtrRef.DEFAULT);
            sectPr.getEGHdrFtrReferences().add(headerRef);

            org.docx4j.wml.FooterReference footerRef = FACTORY.createFooterReference();
            footerRef.setId(footerRel.getId());
            footerRef.setType(org.docx4j.wml.HdrFtrRef.DEFAULT);
            sectPr.getEGHdrFtrReferences().add(footerRef);

            main.getJaxbElement().getBody().setSectPr(sectPr);

            pkg.save(out);
            return new DocPayload(out.toByteArray(), DocType.DOCX.fileName("docx4j-official"), DocType.DOCX);
        } catch (Exception ex) {
            throw new DocException("docx4j 页眉页脚处理失败", ex);
        }
    }

    /** 造一个用于演示替换的源文档（真实项目里这是外部上传的文件）。 */
    public byte[] buildSourceWithPlaceholders() {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            WordprocessingMLPackage pkg = WordprocessingMLPackage.createPackage();
            MainDocumentPart main = pkg.getMainDocumentPart();
            main.addStyledParagraphOfText("Title", "采购合同");
            main.addParagraphOfText("甲方：${party}");
            main.addParagraphOfText("合同编号：${contractNo}");
            main.addParagraphOfText("签订日期：${date}");
            pkg.save(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new DocException("构造源文档失败", ex);
        }
    }

    /**
     * 按段落聚合文本后替换，规避「占位符被拆进多个 Run」的坑。
     * <p>
     * 做法：把段落内所有 Text 拼成整串 → 替换 → 结果写回第一个 Text，其余清空。
     * 代价是段落内的<b>局部</b>字符样式会被统一成第一个 Run 的样式；
     * 若必须保留逐字样式，就得做 Run 级别的区间映射，复杂度高得多。
     * 对「整段同一样式」的合同/公文场景，这个折中是划算的。
     */
    private void replaceInParagraph(P paragraph, Map<String, String> variables) {
        List<Text> texts = new java.util.ArrayList<>();
        collectTexts(paragraph.getContent(), texts);
        if (texts.isEmpty()) {
            return;
        }
        StringBuilder merged = new StringBuilder();
        for (Text text : texts) {
            merged.append(text.getValue() == null ? "" : text.getValue());
        }
        String replaced = merged.toString();
        Map<String, String> safeVars = variables == null ? new HashMap<>() : variables;
        for (Map.Entry<String, String> entry : safeVars.entrySet()) {
            replaced = replaced.replace(entry.getKey(), entry.getValue() == null ? "" : entry.getValue());
        }
        texts.get(0).setValue(replaced);
        for (int i = 1; i < texts.size(); i++) {
            texts.get(i).setValue("");
        }
    }

    /** 递归收集节点下的所有 Text（Run 可能嵌在超链接、smartTag 等容器里）。 */
    private void collectTexts(List<Object> content, List<Text> sink) {
        for (Object obj : content) {
            Object unwrapped = org.docx4j.XmlUtils.unwrap(obj);
            if (unwrapped instanceof Text) {
                sink.add((Text) unwrapped);
            } else if (unwrapped instanceof R) {
                collectTexts(((R) unwrapped).getContent(), sink);
            } else if (unwrapped instanceof jakarta.xml.bind.JAXBElement) {
                Object value = ((jakarta.xml.bind.JAXBElement<?>) unwrapped).getValue();
                if (value instanceof R) {
                    collectTexts(((R) value).getContent(), sink);
                }
            }
        }
    }

    private P paragraphOf(String text) {
        P para = FACTORY.createP();
        R run = FACTORY.createR();
        Text node = FACTORY.createText();
        node.setValue(text);
        run.getContent().add(node);
        para.getContent().add(run);
        return para;
    }
}