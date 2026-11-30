package com.allst.boot.doc.excel;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;

/**
 * Excel 行模型。EasyExcel / Fesod 靠 {@code @ExcelProperty} 做「字段 ↔ 列」映射。
 * <p>
 * 注意：Fesod 的注解包名已改为 {@code org.apache.fesod.sheet.annotation}，
 * 所以本类只带 EasyExcel 注解，Fesod 侧用 {@link FesodRow} 单独定义，
 * 这样两个库可以并存对比而不互相污染。
 */
@ColumnWidth(20)
public class ExcelRow {

    @ExcelProperty("编号")
    private Integer id;

    @ExcelProperty("名称")
    private String name;

    @ExcelProperty("描述")
    @ColumnWidth(50)
    private String desc;

    public ExcelRow() {
    }

    public ExcelRow(Integer id, String name, String desc) {
        this.id = id;
        this.name = name;
        this.desc = desc;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDesc() {
        return desc;
    }

    public void setDesc(String desc) {
        this.desc = desc;
    }
}