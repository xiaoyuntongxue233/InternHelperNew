package com.zhou.internhelper.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 地点解析契约测试：覆盖省/市/区前缀残留问题 */
class RegionCatalogTest {

    private final RegionCatalog catalog = new RegionCatalog();

    private void assertRegion(String raw, String province, String city, String district) {
        RegionCatalog.Region r = catalog.parse(raw);
        assertAll("解析 " + raw,
                () -> assertEquals(province, r.province(), "province"),
                () -> assertEquals(city, r.city(), "city"),
                () -> assertEquals(district, r.district(), "district"));
    }

    @Test
    void 城市加区县() {
        assertRegion("广州海珠区", "广东", "广州", "海珠区");
    }

    @Test
    void 城市带市字加区县不留前缀() {
        assertRegion("广州市海珠区", "广东", "广州", "海珠区");
    }

    @Test
    void 省加市带市字加区县() {
        assertRegion("广东省广州市海珠区", "广东", "广州", "海珠区");
    }

    @Test
    void 省加市不加市字() {
        assertRegion("广东广州天河区", "广东", "广州", "天河区");
    }

    @Test
    void 直辖市海淀区() {
        assertRegion("北京海淀区", "北京", "北京", "海淀区");
    }

    @Test
    void 直辖市带市字() {
        assertRegion("北京市海淀区", "北京", "北京", "海淀区");
    }

    @Test
    void 只有城市名() {
        assertRegion("深圳", "广东", "深圳", null);
    }

    @Test
    void 带间隔符与空格() {
        assertRegion("上海市 · 浦东新区", "上海", "上海", "浦东新区");
    }

    @Test
    void 多base顿号只取首段不产生伪区县() {
        assertRegion("上海市、杭州市", "上海", "上海", null);
    }

    @Test
    void 多base半角逗号只取首段() {
        assertRegion("武汉市,北京市", "湖北", "武汉", null);
    }

    @Test
    void 多base城市名无市字只取首段() {
        assertRegion("北京、杭州", "北京", "北京", null);
    }

    @Test
    void 伪区县后缀不会被保留() {
        assertRegion("上海、杭州市", "上海", "上海", null);
    }

    @Test
    void parseAll拆出全部base且顺序去重() {
        var rs = catalog.parseAll("北京/上海/东莞/南京/武汉/上海");
        assertEquals(5, rs.size(), "重复上海只保留一次");
        assertEquals("北京", rs.get(0).city());
        assertEquals("上海", rs.get(1).city());
        assertEquals("东莞", rs.get(2).city());
        assertEquals("南京", rs.get(3).city());
        assertEquals("武汉", rs.get(4).city());
    }

    @Test
    void parseAll单值仍返回一条() {
        var rs = catalog.parseAll("广州海珠区");
        assertEquals(1, rs.size());
        assertEquals("广东", rs.get(0).province());
        assertEquals("广州", rs.get(0).city());
        assertEquals("海珠区", rs.get(0).district());
    }

    @Test
    void parseAll跳过无法识别的片段() {
        var rs = catalog.parseAll("北京、unknown、杭州");
        assertEquals(2, rs.size());
        assertEquals("北京", rs.get(0).city());
        assertEquals("杭州", rs.get(1).city());
    }

    @Test
    void parseAll逗号空格混用() {
        var rs = catalog.parseAll("上海市、杭州市, 武汉市");
        assertEquals(3, rs.size());
        assertEquals("上海", rs.get(0).city());
        assertEquals("杭州", rs.get(1).city());
        assertEquals("武汉", rs.get(2).city());
    }
}
