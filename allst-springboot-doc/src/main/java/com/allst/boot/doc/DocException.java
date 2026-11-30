package com.allst.boot.doc;

/**
 * 文档处理统一异常。
 * <p>
 * 各库抛的异常五花八门（IOException / Docx4JException / InvalidFormatException / DocumentException），
 * 业务层不该关心底层库类型。统一包装成本异常后，控制器只需处理一种，
 * 也便于 {@link com.allst.boot.doc.web.DocExceptionHandler} 集中转成 JSON 错误响应。
 */
public class DocException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DocException(String message) {
        super(message);
    }

    public DocException(String message, Throwable cause) {
        super(message, cause);
    }
}