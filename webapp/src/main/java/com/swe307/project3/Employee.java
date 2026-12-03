package com.swe307.project3;

import java.io.Serializable;
import java.math.BigDecimal;

/** emp + dept + yonetici adi (MySQL'den). Redis'te saklanabilmesi icin Serializable. */
public record Employee(
        int empno,
        String ename,
        String job,
        String mgrName,
        BigDecimal sal,
        BigDecimal comm,
        int deptno,
        String dname,
        String img) implements Serializable {
}
