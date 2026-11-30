package com.allst.boot.doc;

/**
 * 文档类型：把「扩展名 + MIME + 下载文件名后缀」收敛到一处。
 * <p>
 * 业务价值：控制器下载响应头必须给对 Content-Type，否则浏览器可能当成文本直接打开。
 * 散落各处写字符串容易写错（xlsx 的 MIME 很长），枚举统一后调用方只传类型。
 */
public enum DocType {

    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    PPTX("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
    PDF("pdf", "application/pdf");

    private final String extension;
    private final String contentType;

    DocType(String extension, String contentType) {
        this.extension = extension;
        this.contentType = contentType;
    }

    public String getExtension() {
        return extension;
    }

    public String getContentType() {
        return contentType;
    }

    /** 拼下载文件名，如 report.xlsx。 */
    public String fileName(String baseName) {
        return baseName + "." + extension;
    }
}