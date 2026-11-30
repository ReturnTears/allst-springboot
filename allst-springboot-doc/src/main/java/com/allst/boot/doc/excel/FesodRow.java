package com.allst.boot.doc.excel;

import org.apache.fesod.sheet.annotation.ExcelProperty;
import org.apache.fesod.sheet.annotation.write.style.ColumnWidth;

/**
 * Fesod 行模型。与 {@link ExcelRow} 结构一致，只是注解换成 Fesod 自己的包名。
 * <p>
 * 这正体现了 EasyExcel → Fesod 的迁移成本：<b>API 几乎相同，主要是改包名</b>。
 */
@ColumnWidth(20)
public class FesodRow {

    @ExcelProperty("编号")
    private Integer id;

    @ExcelProperty("名称")
    private String name;

    @ExcelProperty("描述")
    @ColumnWidth(50)
    private String desc;

    public FesodRow() {
    }

    public FesodRow(Integer id, String name, String desc) {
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