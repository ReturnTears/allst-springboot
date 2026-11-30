package com.allst.boot.doc;

/**
 * 导出结果：文件字节 + 文件名 + 类型。
 * <p>
 * 服务层只负责产出 {@code DocPayload}，不碰 HttpServletResponse；
 * 控制器统一把它写成下载响应。这样服务层可脱离 Web 环境单测（本模块测试正是这么做的）。
 * <p>
 * 注意：这里用 byte[] 而非 OutputStream，是为了「先完整生成再输出」。
 * 若生成中途失败，还能返回 JSON 错误；一旦往响应流写过字节，就无法再改状态码了。
 * 超大文件应改为流式直写，见文档中的取舍说明。
 */
public class DocPayload {

    private final byte[] content;
    private final String fileName;
    private final DocType type;

    public DocPayload(byte[] content, String fileName, DocType type) {
        this.content = content;
        this.fileName = fileName;
        this.type = type;
    }

    public byte[] getContent() {
        return content;
    }

    public String getFileName() {
        return fileName;
    }

    public DocType getType() {
        return type;
    }

    public int size() {
        return content == null ? 0 : content.length;
    }
}